package neotinkers.bridge.translator;

import neotinkers.bridge.translator.legacy.Hierarchy;
import neotinkers.bridge.translator.legacy.LegacyRules;
import neotinkers.bridge.translator.legacy.LegacyTranslator;
import neotinkers.bridge.translator.remap.RemappedClass;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mixin rewriting, listeners of missing events and data generation stubs, on small synthetic classes. */
class LegacyMixinTest {
    private static final String ITEM = "net/minecraft/world/item/Item";
    private static final String SWORD = "net/minecraft/world/item/SwordItem";
    private static final String LEVEL = "Lnet/minecraft/world/level/Level;";
    private static final String CONTEXT = "Lnet/minecraft/world/item/Item$TooltipContext;";
    private static final String CI = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
    private static final String RULES = """
            override net/minecraft/world/item/Item appendHoverText (Lnet/minecraft/world/level/Level;)V -> appendHoverText (Lnet/minecraft/world/item/Item$TooltipContext;)V args $0:legacy/Items.level
            method net/minecraft/world/item/Item oldName ()V -> newName
            mixinmove x/Behavior getProjectile -> y/Dispense getProjectile (Lnet/minecraft/world/level/Level;)Ljava/lang/Object;
            mixinmove x/Other getThing -> y/Dispense getThing (Lnet/minecraft/world/level/Level;I)Ljava/lang/Object;
            type old/Layer net/minecraft/world/item/Item
            """;

    private static Hierarchy.Node target(String name) {
        return switch (name) {
            case SWORD -> new Hierarchy.Node(ITEM, List.of(), false);
            case ITEM, "net/minecraft/world/level/Level" -> new Hierarchy.Node("java/lang/Object", List.of(), false);
            default -> null;
        };
    }

    private static Map<String, ClassNode> translate(java.util.function.UnaryOperator<LegacyTranslator> setup, Map<String, Map<String, String>> refmap,
                                                    ClassNode... classes) {
        Map<String, RemappedClass> in = new LinkedHashMap<>();
        for (ClassNode c : classes) {
            ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            c.accept(cw);
            ClassNode copy = new ClassNode();
            new ClassReader(cw.toByteArray()).accept(copy, 0);
            in.put(c.name, new RemappedClass(c.name, copy, Set.of(), cw.toByteArray()));
        }
        LegacyRules rules = LegacyRules.parse(RULES);
        assertTrue(rules.errors().isEmpty(), rules.errors().toString());
        LegacyTranslator t = setup.apply(new LegacyTranslator(rules, LegacyMixinTest::target).withRefmap(refmap));
        Map<String, ClassNode> out = new LinkedHashMap<>();
        t.translate(in).classes().forEach((name, bytes) -> {
            ClassNode n = new ClassNode();
            new ClassReader(bytes).accept(n, 0);
            out.put(name, n);
        });
        return out;
    }

    private static ClassNode cls(String name) {
        ClassNode c = new ClassNode();
        c.version = Opcodes.V17;
        c.access = Opcodes.ACC_PUBLIC;
        c.name = name;
        c.superName = "java/lang/Object";
        return c;
    }

    private static MethodNode method(int access, String name, String desc) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        return m;
    }

    private static AnnotationNode annotation(String desc, Object... values) {
        AnnotationNode a = new AnnotationNode(desc);
        a.values = new ArrayList<>(List.of(values));
        return a;
    }

    private static MethodNode find(ClassNode c, String name) {
        return c.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElse(null);
    }

    @Test
    void injectIntoChangedHookIsRetargetedWithBridgeHandler() {
        ClassNode mixin = cls("a/SwordMixin");
        mixin.visibleAnnotations = new ArrayList<>(List.of(annotation("Lorg/spongepowered/asm/mixin/Mixin;", "value", List.of(Type.getObjectType(SWORD)))));
        MethodNode handler = method(Opcodes.ACC_PRIVATE, "onTooltip", "(" + LEVEL + CI + ")V");
        AnnotationNode at = annotation("Lorg/spongepowered/asm/mixin/injection/At;", "value", "HEAD");
        handler.visibleAnnotations = new ArrayList<>(List.of(annotation("Lorg/spongepowered/asm/mixin/injection/Inject;",
                "method", List.of("tooltip"), "at", List.of(at))));
        mixin.methods.add(handler);
        Map<String, Map<String, String>> refmap = new HashMap<>();
        refmap.put("a/SwordMixin", new HashMap<>(Map.of("tooltip", "L" + SWORD + ";appendHoverText(" + LEVEL + ")V")));

        ClassNode out = translate(t -> t, refmap, mixin).get("a/SwordMixin");
        assertEquals("L" + SWORD + ";appendHoverText(" + CONTEXT + ")V", refmap.get("a/SwordMixin").get("tooltip"));
        MethodNode bridge = find(out, "onTooltip$neotinkersBridge");
        assertNotNull(bridge, "bridge handler");
        assertEquals("(" + CONTEXT + CI + ")V", bridge.desc);
        assertNotNull(bridge.visibleAnnotations, "the @Inject moved to the bridge");
        assertNull(find(out, "onTooltip").visibleAnnotations == null ? null : find(out, "onTooltip").visibleAnnotations.stream()
                .filter(a -> a.desc.endsWith("Inject;")).findFirst().orElse(null), "old handler keeps no @Inject");
    }

    private static ClassNode projectileMixin(String name, String owner, String method) {
        ClassNode mixin = cls(name);
        mixin.visibleAnnotations = new ArrayList<>(List.of(annotation("Lorg/spongepowered/asm/mixin/Mixin;", "value", List.of(Type.getObjectType(owner)))));
        MethodNode handler = method(Opcodes.ACC_PROTECTED, "swap", "(" + LEVEL + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V");
        AnnotationNode at = annotation("Lorg/spongepowered/asm/mixin/injection/At;", "value", "HEAD");
        handler.visibleAnnotations = new ArrayList<>(List.of(annotation("Lorg/spongepowered/asm/mixin/injection/Inject;",
                "method", List.of(method), "at", List.of(at), "cancellable", true)));
        mixin.methods.add(handler);
        return mixin;
    }

    private static Object mixinValue(ClassNode c) {
        AnnotationNode a = c.visibleAnnotations.stream().filter(x -> x.desc.endsWith("/Mixin;")).findFirst().orElseThrow();
        return a.values.get(a.values.indexOf("value") + 1);
    }

    @Test
    void injectionTakingArgumentsMovesWhenTheNewMethodHasThem() {
        ClassNode moved = translate(t -> t, new HashMap<>(), projectileMixin("a/ArrowMixin", "x/Behavior", "getProjectile")).get("a/ArrowMixin");
        assertEquals(List.of(Type.getObjectType("y/Dispense")), mixinValue(moved), "mixin now targets the class with the code");
        AnnotationNode inject = find(moved, "swap").visibleAnnotations.get(0);
        assertEquals(List.of("getProjectile(" + LEVEL + ")Ljava/lang/Object;"), inject.values.get(inject.values.indexOf("method") + 1));

        // the handler takes (Level) but the new method takes (Level, int): not moved
        ClassNode kept = translate(t -> t, new HashMap<>(), projectileMixin("a/OtherMixin", "x/Other", "getThing")).get("a/OtherMixin");
        assertEquals(List.of(Type.getObjectType("x/Other")), mixinValue(kept));
    }

    @Test
    void mixinIntoMovedClassKeepsWorking() {
        // a mixin into another mod's private class (text target), listing interfaces of its target that are gone and a shadow
        // of a removed method (Extended Tinker's dragon and hippocampus mixins next to Ice and Fire: Community Edition)
        ClassNode mixin = cls("a/LayerMixin");
        mixin.access |= Opcodes.ACC_ABSTRACT;
        mixin.visibleAnnotations = new ArrayList<>(List.of(annotation("Lorg/spongepowered/asm/mixin/Mixin;", "targets", List.of("old.Layer"))));
        mixin.interfaces = new ArrayList<>(List.of("gone/IDropArmor", "net/minecraft/world/level/Level", "java/lang/Runnable"));
        MethodNode unused = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "getArmorOrdinal", "()I", null, null);
        unused.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        MethodNode used = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "getVariant", "()I", null, null);
        used.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        MethodNode caller = new MethodNode(Opcodes.ACC_PUBLIC, "variantPlusOne", "()I", null, null);
        caller.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        caller.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKEVIRTUAL, "a/LayerMixin", "getVariant", "()I", false));
        caller.instructions.add(new InsnNode(Opcodes.ICONST_1));
        caller.instructions.add(new InsnNode(Opcodes.IADD));
        caller.instructions.add(new InsnNode(Opcodes.IRETURN));
        mixin.methods.add(unused);
        mixin.methods.add(used);
        mixin.methods.add(caller);

        ClassNode out = translate(t -> t, new HashMap<>(), mixin).get("a/LayerMixin");
        AnnotationNode m = out.visibleAnnotations.stream().filter(x -> x.desc.endsWith("/Mixin;")).findFirst().orElseThrow();
        assertEquals(List.of("net.minecraft.world.item.Item"), m.values.get(m.values.indexOf("targets") + 1), "text target under its new name");
        assertEquals(List.of("net/minecraft/world/level/Level", "java/lang/Runnable"), out.interfaces, "the missing interface goes, others stay");
        assertNull(find(out, "getArmorOrdinal"), "unused shadow of a removed method dropped");
        assertNotNull(find(out, "getVariant"), "a shadow that is called stays");
    }

    @Test
    void listenerForMissingEventIsRemoved() {
        ClassNode c = cls("a/Events");
        String sub = "Lnet/minecraftforge/eventbus/api/SubscribeEvent;";
        MethodNode missing = method(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "onSwim", "(Lbe/florens/Missing;)V");
        missing.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(sub)));
        MethodNode present = method(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "onLevel", "(" + LEVEL + ")V");
        present.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(sub)));
        c.methods.add(missing);
        c.methods.add(present);
        ClassNode out = translate(t -> t, new HashMap<>(), c).get("a/Events");
        assertNull(find(out, "onSwim"));
        assertNotNull(find(out, "onLevel"));
    }

    @Test
    void dataGenerationInstanceMethodsAreStubbedStaticsKept() {
        ClassNode c = cls("a/Recipes");
        c.methods.add(method(Opcodes.ACC_PUBLIC, "buildRecipes", "()V"));
        c.methods.add(method(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "register", "()V"));
        ClassNode out = translate(t -> t.withStubs((cls, m) -> cls.equals("a/Recipes") && (m.access & Opcodes.ACC_STATIC) == 0),
                new HashMap<>(), c).get("a/Recipes");
        MethodNode stubbed = find(out, "buildRecipes");
        assertTrue(stubbed.instructions.getFirst() instanceof TypeInsnNode t && t.desc.equals("java/lang/UnsupportedOperationException"));
        assertEquals(Opcodes.RETURN, find(out, "register").instructions.getFirst().getOpcode());
    }
}
