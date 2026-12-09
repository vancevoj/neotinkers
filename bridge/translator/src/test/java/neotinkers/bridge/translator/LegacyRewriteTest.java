package neotinkers.bridge.translator;

import neotinkers.bridge.translator.legacy.Hierarchy;
import neotinkers.bridge.translator.legacy.LegacyRules;
import neotinkers.bridge.translator.legacy.LegacyTranslator;
import neotinkers.bridge.translator.remap.RemappedClass;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The legacy rewrite on small synthetic classes: every rule kind, checked on the output bytecode. */
class LegacyRewriteTest {
    private static final String RL = "net/minecraft/resources/ResourceLocation";
    private static final String STACK = "net/minecraft/world/item/ItemStack";
    private static final String TAG = "net/minecraft/nbt/CompoundTag";
    private static final String ENTITY = "net/minecraft/world/entity/LivingEntity";
    private static final String PLAYER = "net/minecraft/world/entity/player/Player";
    private static final String EFFECT = "net/minecraft/world/effect/MobEffect";
    private static final String ITEM = "net/minecraft/world/item/Item";
    private static final String WIDGET = "net/minecraft/client/gui/components/AbstractWidget";
    private static final String RENDER = "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V";
    private static final String SCREEN = "net/minecraft/client/gui/screens/Screen";

    private static final String RULES = """
            type net/minecraftforge/eventbus/api/ net/neoforged/bus/api/
            type net/minecraftforge/fml/ net/neoforged/fml/
            implements net/minecraft/world/item/crafting/RecipeSerializer -> legacy/LegacyRecipeSerializer
            samret legacy/CodecType codec ()Lcom/mojang/serialization/Codec; -> ()Lcom/mojang/serialization/MapCodec; conv legacy/Codecs.mapCodec
            implement net/minecraft/world/item/Item getDefaultThing ()Lnet/minecraft/world/item/ItemStack; -> static legacy/Items defaultThing
            implement legacy/IFormula getUsedInputs ()[Z -> static legacy/Formulas usedInputs (Ljava/lang/Object;)[Z
            implement net/minecraft/world/item/Item getModifiers ()I -> static legacy/Items modifiers if getModifiers (Lnet/minecraft/world/entity/EquipmentSlot;)I
            superctor net/minecraft/world/item/SwordItem (Lnet/minecraft/world/item/Tier;IFLnet/minecraft/world/item/Item$Properties;)V -> (Lnet/minecraft/world/item/Tier;Lnet/minecraft/world/item/Item$Properties;)V ops conv:legacy/Items.toolArgs:(IFLnet/minecraft/world/item/Item$Properties;)Llegacy/Items$ToolArgs;,dup2,conv:legacy/Items.swordProperties:(Lnet/minecraft/world/item/Tier;Llegacy/Items$ToolArgs;)Lnet/minecraft/world/item/Item$Properties;,swap,pop
            type net/minecraft/core/OldSource net/minecraft/core/dispenser/NewSource
            new net/minecraft/resources/ResourceLocation (Ljava/lang/String;Ljava/lang/String;)V -> static net/minecraft/resources/ResourceLocation fromNamespaceAndPath
            method net/minecraft/world/item/ItemStack getTag ()Lnet/minecraft/nbt/CompoundTag; -> static legacy/Stacks getTag
            method net/minecraft/world/entity/LivingEntity hasEffect (Lnet/minecraft/world/effect/MobEffect;)Z -> static legacy/Effects hasEffect
            method net/minecraft/core/OldSource getPos ()I -> pos
            unwrap net/minecraft/world/effect/MobEffects Lnet/minecraft/world/effect/MobEffect;
            override net/minecraft/world/item/Item appendHoverText (Lnet/minecraft/world/level/Level;)V -> appendHoverText (Lnet/minecraft/world/item/Item$TooltipContext;)V args $0:legacy/Items.level superargs $0:legacy/Items.context
            method net/minecraft/world/item/ArmorItem$Type values ()[Lnet/minecraft/world/item/ArmorItem$Type; -> static legacy/Items armorTypes
            override net/minecraft/world/item/Item willBreak (ILnet/minecraft/nbt/CompoundTag;)V -> willBreak (ILnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/nbt/CompoundTag; ret $1
            supercall net/minecraft/client/gui/screens/Screen render (Lnet/minecraft/client/gui/GuiGraphics;IIF)V -> static legacy/Gui screenRender
            unfinal net/minecraft/client/gui/components/AbstractWidget render (Lnet/minecraft/client/gui/GuiGraphics;IIF)V -> legacy/WidgetRender neotinkers$render super legacy/Widgets render
            """;

    /** Target hierarchy: Player extends LivingEntity, Item is a class, NewSource is a class (OldSource was an interface). */
    private static Hierarchy.Node target(String name) {
        return switch (name) {
            case PLAYER -> new Hierarchy.Node(ENTITY, List.of(), false);
            case "legacy/IFormula" -> new Hierarchy.Node("java/lang/Object", List.of(), true);
            case ENTITY, ITEM, STACK, RL, WIDGET, SCREEN, "net/minecraft/core/dispenser/NewSource" -> new Hierarchy.Node("java/lang/Object", List.of(), false);
            default -> null;
        };
    }

    private static Map<String, ClassNode> translate(ClassNode... classes) {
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
        LegacyTranslator.Result r = new LegacyTranslator(rules, LegacyRewriteTest::target).translate(in);
        Map<String, ClassNode> out = new LinkedHashMap<>();
        r.classes().forEach((name, bytes) -> {
            ClassNode n = new ClassNode();
            new ClassReader(bytes).accept(n, 0);
            out.put(name, n);
        });
        return out;
    }

    private static ClassNode newClass(String name, String superName) {
        ClassNode c = new ClassNode();
        c.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, superName, null);
        return c;
    }

    private static MethodNode method(ClassNode c, String name) {
        for (MethodNode m : c.methods) {
            if (m.name.equals(name)) {
                return m;
            }
        }
        throw new AssertionError("no method " + name + " in " + c.name);
    }

    private static List<AbstractInsnNode> insns(MethodNode m) {
        List<AbstractInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) {
            if (i.getOpcode() >= 0) {
                out.add(i);
            }
        }
        return out;
    }

    @Test
    void constructorBecomesFactoryAndNewDupIsRemoved() {
        ClassNode c = newClass("addon/A", "java/lang/Object");
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "id", "()L" + RL + ";", null, null);
        mv.visitCode();
        mv.visitTypeInsn(Opcodes.NEW, RL);
        mv.visitInsn(Opcodes.DUP);
        mv.visitLdcInsn("a");
        mv.visitLdcInsn("b");
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, RL, "<init>", "(Ljava/lang/String;Ljava/lang/String;)V", false);
        mv.visitInsn(Opcodes.ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        MethodNode m = method(translate(c).get("addon/A"), "id");
        List<AbstractInsnNode> code = insns(m);
        assertFalse(code.stream().anyMatch(i -> i instanceof TypeInsnNode), "NEW must be gone");
        MethodInsnNode call = (MethodInsnNode) code.get(2);
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
        assertEquals("fromNamespaceAndPath", call.name);
        assertEquals("(Ljava/lang/String;Ljava/lang/String;)L" + RL + ";", call.desc);
    }

    @Test
    void instanceCallBecomesStaticHelperAndSubclassOwnersMatch() {
        ClassNode c = newClass("addon/B", "java/lang/Object");
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "f", "(L" + STACK + ";L" + PLAYER + ";L" + EFFECT + ";)Z", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, STACK, "getTag", "()L" + TAG + ";", false);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitVarInsn(Opcodes.ALOAD, 2);
        // owner is the subclass, the rule is written for LivingEntity
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, PLAYER, "hasEffect", "(L" + EFFECT + ";)Z", false);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        List<AbstractInsnNode> code = insns(method(translate(c).get("addon/B"), "f"));
        MethodInsnNode getTag = (MethodInsnNode) code.get(1);
        assertEquals("legacy/Stacks", getTag.owner);
        assertEquals("(L" + STACK + ";)L" + TAG + ";", getTag.desc);
        MethodInsnNode hasEffect = (MethodInsnNode) code.get(5);
        assertEquals("legacy/Effects", hasEffect.owner);
        assertEquals(Opcodes.INVOKESTATIC, hasEffect.getOpcode());
        assertEquals("(L" + ENTITY + ";L" + EFFECT + ";)Z", hasEffect.desc);
    }

    @Test
    void holderConstantIsUnwrapped() {
        ClassNode c = newClass("addon/C", "java/lang/Object");
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "e", "()L" + EFFECT + ";", null, null);
        mv.visitCode();
        mv.visitFieldInsn(Opcodes.GETSTATIC, "net/minecraft/world/effect/MobEffects", "WITHER", "L" + EFFECT + ";");
        mv.visitInsn(Opcodes.ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        List<AbstractInsnNode> code = insns(method(translate(c).get("addon/C"), "e"));
        assertEquals("Lnet/minecraft/core/Holder;", ((FieldInsnNode) code.get(0)).desc);
        assertEquals("value", ((MethodInsnNode) code.get(1)).name);
        assertEquals(EFFECT, ((TypeInsnNode) code.get(2)).desc);
    }

    @Test
    void overrideGetsBridgeAndSuperCallGetsConverted() {
        ClassNode c = newClass("addon/MyItem", ITEM);
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_PUBLIC, "appendHoverText", "(Lnet/minecraft/world/level/Level;)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, ITEM, "appendHoverText", "(Lnet/minecraft/world/level/Level;)V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        ClassNode out = translate(c).get("addon/MyItem");
        MethodNode bridge = out.methods.stream()
                .filter(m -> m.name.equals("appendHoverText") && m.desc.equals("(Lnet/minecraft/world/item/Item$TooltipContext;)V"))
                .findFirst().orElse(null);
        assertNotNull(bridge, "new signature bridge missing");
        List<AbstractInsnNode> b = insns(bridge);
        assertEquals("level", ((MethodInsnNode) b.get(2)).name);
        assertEquals("(Lnet/minecraft/world/level/Level;)V", ((MethodInsnNode) b.get(3)).desc);
        MethodNode old = out.methods.stream()
                .filter(m -> m.name.equals("appendHoverText") && m.desc.equals("(Lnet/minecraft/world/level/Level;)V")).findFirst().orElseThrow();
        MethodInsnNode superCall = (MethodInsnNode) insns(old).get(2);
        assertEquals("addon/MyItem", superCall.owner);
        assertTrue(superCall.name.startsWith("legacy$super$appendHoverText"));
        MethodNode superBridge = method(out, superCall.name);
        List<AbstractInsnNode> sb = insns(superBridge);
        assertEquals("context", ((MethodInsnNode) sb.get(2)).name);
        MethodInsnNode realSuper = (MethodInsnNode) sb.get(3);
        assertEquals(ITEM, realSuper.owner);
        assertEquals("(Lnet/minecraft/world/item/Item$TooltipContext;)V", realSuper.desc);
    }

    @Test
    void callsResolvingToAddonCodeAreLeftAlone() {
        // addon/Base extends Item and declares the old method; addon/Sub calls super on it: no bridge, no loop
        ClassNode base = newClass("addon/Base", ITEM);
        MethodVisitor mv = base.visitMethod(Opcodes.ACC_PUBLIC, "appendHoverText", "(Lnet/minecraft/world/level/Level;)V", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        ClassNode sub = newClass("addon/Sub", "addon/Base");
        mv = sub.visitMethod(Opcodes.ACC_PUBLIC, "appendHoverText", "(Lnet/minecraft/world/level/Level;)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "addon/Base", "appendHoverText", "(Lnet/minecraft/world/level/Level;)V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        ClassNode out = translate(base, sub).get("addon/Sub");
        MethodNode old = out.methods.stream()
                .filter(m -> m.name.equals("appendHoverText") && m.desc.equals("(Lnet/minecraft/world/level/Level;)V")).findFirst().orElseThrow();
        MethodInsnNode call = (MethodInsnNode) insns(old).get(2);
        assertEquals("addon/Base", call.owner);
        assertEquals("appendHoverText", call.name);
    }

    @Test
    void interfaceTurnedClassGetsInvokeVirtual() {
        ClassNode c = newClass("addon/D", "java/lang/Object");
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "p", "(Lnet/minecraft/core/OldSource;)I", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKEINTERFACE, "net/minecraft/core/OldSource", "getPos", "()I", true);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        ClassNode out = translate(c).get("addon/D");
        MethodNode m = method(out, "p");
        assertEquals("(Lnet/minecraft/core/dispenser/NewSource;)I", m.desc);
        MethodInsnNode call = (MethodInsnNode) insns(m).get(1);
        assertEquals(Opcodes.INVOKEVIRTUAL, call.getOpcode());
        assertEquals("net/minecraft/core/dispenser/NewSource", call.owner);
        assertEquals("pos", call.name);
        assertFalse(call.itf);
    }

    @Test
    void configListenersSkipUnloading() {
        // the 1.20.1 MDK template: one static listener for every config event, reading the values
        String event = "net/minecraftforge/fml/event/config/ModConfigEvent";
        ClassNode c = newClass("addon/Config", "java/lang/Object");
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_STATIC, "onLoad", "(L" + event + ";)V", null, null);
        mv.visitCode();
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "addon/Config", "read", "()V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        MethodNode m = method(translate(c).get("addon/Config"), "onLoad");
        assertEquals("(Lnet/neoforged/fml/event/config/ModConfigEvent;)V", m.desc);
        List<AbstractInsnNode> code = insns(m);
        assertEquals(Opcodes.ALOAD, code.get(0).getOpcode());
        assertEquals(0, ((VarInsnNode) code.get(0)).var);
        assertEquals("net/neoforged/fml/event/config/ModConfigEvent$Unloading", ((TypeInsnNode) code.get(1)).desc);
        assertEquals(Opcodes.IFEQ, code.get(2).getOpcode());
        assertEquals(Opcodes.RETURN, code.get(3).getOpcode());
        assertEquals("read", ((MethodInsnNode) code.get(4)).name);
    }

    @Test
    void swordSuperConstructorKeepsTheTier() {
        String sword = "net/minecraft/world/item/SwordItem";
        String oldDesc = "(Lnet/minecraft/world/item/Tier;IFLnet/minecraft/world/item/Item$Properties;)V";
        ClassNode c = newClass("addon/Knife", sword);
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Lnet/minecraft/world/item/Tier;Lnet/minecraft/world/item/Item$Properties;)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitInsn(Opcodes.ICONST_3);
        mv.visitLdcInsn(-2.4f);
        mv.visitVarInsn(Opcodes.ALOAD, 2);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, sword, "<init>", oldDesc, false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        List<AbstractInsnNode> code = insns(method(translate(c).get("addon/Knife"), "<init>"));
        // this, tier, 3, -2.4, props -> toolArgs, dup2, swordProperties, swap, pop -> super(tier, props)
        assertEquals("toolArgs", ((MethodInsnNode) code.get(5)).name);
        assertEquals(Opcodes.DUP2, code.get(6).getOpcode());
        assertEquals("swordProperties", ((MethodInsnNode) code.get(7)).name);
        assertEquals(Opcodes.SWAP, code.get(8).getOpcode());
        assertEquals(Opcodes.POP, code.get(9).getOpcode());
        MethodInsnNode sup = (MethodInsnNode) code.get(10);
        assertEquals("(Lnet/minecraft/world/item/Tier;Lnet/minecraft/world/item/Item$Properties;)V", sup.desc);
    }

    @Test
    void recipeSerializersImplementTheAdapter() {
        ClassNode c = newClass("addon/MySerializer", "java/lang/Object");
        c.interfaces.add("net/minecraft/world/item/crafting/RecipeSerializer");
        c.interfaces.add("java/lang/Runnable");
        ClassNode out = translate(c).get("addon/MySerializer");
        assertEquals(List.of("legacy/LegacyRecipeSerializer", "java/lang/Runnable"), out.interfaces);
    }

    @Test
    void missingAbstractMethodsAreImplemented() {
        ClassNode concrete = newClass("addon/Arrowish", ITEM);
        ClassNode abstractOne = newClass("addon/Base", ITEM);
        abstractOne.access |= Opcodes.ACC_ABSTRACT;
        ClassNode child = newClass("addon/Child", "addon/Owner");
        ClassNode owner = newClass("addon/Owner", ITEM);
        MethodVisitor mv = owner.visitMethod(Opcodes.ACC_PUBLIC, "getDefaultThing", "()Lnet/minecraft/world/item/ItemStack;", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitInsn(Opcodes.ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, ClassNode> out = translate(concrete, abstractOne, owner, child);
        MethodNode added = method(out.get("addon/Arrowish"), "getDefaultThing");
        MethodInsnNode call = (MethodInsnNode) insns(added).get(1);
        assertEquals("legacy/Items", call.owner);
        assertEquals("(Lnet/minecraft/world/item/Item;)Lnet/minecraft/world/item/ItemStack;", call.desc);
        assertTrue(out.get("addon/Base").methods.stream().noneMatch(m -> m.name.equals("getDefaultThing")), "abstract classes are left alone");
        assertTrue(out.get("addon/Child").methods.stream().noneMatch(m -> m.name.equals("getDefaultThing")), "inherited from an addon class");
    }

    @Test
    void lambdasOfChangedFunctionalInterfacesAreAdapted() {
        ClassNode c = newClass("addon/Types", "java/lang/Object");
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_STATIC, "make", "()Llegacy/CodecType;", null, null);
        mv.visitCode();
        mv.visitInvokeDynamicInsn("codec", "()Llegacy/CodecType;",
                new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false),
                org.objectweb.asm.Type.getType("()Lcom/mojang/serialization/Codec;"),
                new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, "addon/Types", "lambda$make$0", "()Lcom/mojang/serialization/Codec;", false),
                org.objectweb.asm.Type.getType("()Lcom/mojang/serialization/Codec;"));
        mv.visitInsn(Opcodes.ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        mv = c.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "lambda$make$0", "()Lcom/mojang/serialization/Codec;", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitInsn(Opcodes.ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        ClassNode out = translate(c).get("addon/Types");
        org.objectweb.asm.tree.InvokeDynamicInsnNode indy = (org.objectweb.asm.tree.InvokeDynamicInsnNode) insns(method(out, "make")).get(0);
        assertEquals("()Lcom/mojang/serialization/MapCodec;", ((org.objectweb.asm.Type) indy.bsmArgs[0]).getDescriptor());
        org.objectweb.asm.Handle impl = (org.objectweb.asm.Handle) indy.bsmArgs[1];
        MethodNode syn = method(out, impl.getName());
        List<AbstractInsnNode> code = insns(syn);
        assertEquals("lambda$make$0", ((MethodInsnNode) code.get(0)).name);
        assertEquals("mapCodec", ((MethodInsnNode) code.get(1)).name);
    }

    @Test
    void overrideCanReturnAnArgument() {
        ClassNode c = newClass("addon/Breaking", ITEM);
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_PUBLIC, "willBreak", "(ILnet/minecraft/nbt/CompoundTag;)V", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        ClassNode out = translate(c).get("addon/Breaking");
        MethodNode bridge = out.methods.stream()
                .filter(m -> m.name.equals("willBreak") && m.desc.endsWith(")Lnet/minecraft/nbt/CompoundTag;")).findFirst().orElse(null);
        assertNotNull(bridge, "bridge returning the state missing");
        List<AbstractInsnNode> b = insns(bridge);
        assertEquals("willBreak", ((MethodInsnNode) b.get(3)).name);
        assertEquals(Opcodes.ALOAD, b.get(4).getOpcode());
        assertEquals(2, ((org.objectweb.asm.tree.VarInsnNode) b.get(4)).var);
        assertEquals(Opcodes.ARETURN, b.get(5).getOpcode());
    }

    @Test
    void narrowedEnumValuesSkipSwitchTables() {
        String type = "net/minecraft/world/item/ArmorItem$Type";
        ClassNode c = newClass("addon/Armor", "java/lang/Object");
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_STATIC, "loop", "()V", null, null);
        mv.visitCode();
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, type, "values", "()[L" + type + ";", false);
        mv.visitVarInsn(Opcodes.ASTORE, 0);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        mv = c.visitMethod(Opcodes.ACC_STATIC, "table", "()V", null, null);
        mv.visitCode();
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, type, "values", "()[L" + type + ";", false);
        mv.visitInsn(Opcodes.ARRAYLENGTH);
        mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_INT);
        mv.visitVarInsn(Opcodes.ASTORE, 0);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        ClassNode out = translate(c).get("addon/Armor");
        assertEquals("armorTypes", ((MethodInsnNode) insns(method(out, "loop")).get(0)).name);
        assertEquals("values", ((MethodInsnNode) insns(method(out, "table")).get(0)).name, "switch tables keep the full values");
    }

    /** A render override calling super.render on the class named, as javac compiles it. */
    private static void renderCallingSuper(ClassNode c, String superOwner) {
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_PUBLIC, "render", RENDER, null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitVarInsn(Opcodes.ILOAD, 2);
        mv.visitVarInsn(Opcodes.ILOAD, 3);
        mv.visitVarInsn(Opcodes.FLOAD, 4);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superOwner, "render", RENDER, false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
    }

    @Test
    void overridesOfFinalMethodsAreRenamed() {
        ClassNode panel = newClass("addon/Panel", WIDGET);
        ClassNode paged = newClass("addon/Paged", "addon/Panel");
        renderCallingSuper(paged, "addon/Panel");
        ClassNode sub = newClass("addon/Sub", "addon/Paged");
        renderCallingSuper(sub, "addon/Paged");
        ClassNode user = newClass("addon/User", "java/lang/Object");
        MethodVisitor mv = user.visitMethod(Opcodes.ACC_STATIC, "draw", "(Laddon/Paged;)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitInsn(Opcodes.ICONST_0);
        mv.visitInsn(Opcodes.ICONST_0);
        mv.visitInsn(Opcodes.FCONST_0);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "addon/Paged", "render", RENDER, false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, ClassNode> out = translate(panel, paged, sub, user);
        ClassNode p = out.get("addon/Paged");
        assertTrue(p.methods.stream().noneMatch(m -> m.name.equals("render")), "the override of the final method stays");
        MethodNode renamed = method(p, "neotinkers$render");
        assertEquals(RENDER, renamed.desc);
        assertTrue(p.interfaces.contains("legacy/WidgetRender"));
        MethodInsnNode toGame = (MethodInsnNode) insns(renamed).get(5);
        assertEquals(Opcodes.INVOKESTATIC, toGame.getOpcode());
        assertEquals("legacy/Widgets", toGame.owner);
        assertEquals("render", toGame.name);
        assertEquals("(L" + WIDGET + ";Lnet/minecraft/client/gui/GuiGraphics;IIF)V", toGame.desc);
        MethodInsnNode toAddon = (MethodInsnNode) insns(method(out.get("addon/Sub"), "neotinkers$render")).get(5);
        assertEquals(Opcodes.INVOKESPECIAL, toAddon.getOpcode());
        assertEquals("addon/Paged", toAddon.owner);
        assertEquals("neotinkers$render", toAddon.name);
        MethodInsnNode call = (MethodInsnNode) insns(method(out.get("addon/User"), "draw")).get(5);
        assertEquals("render", call.name, "plain calls reach the final method, which runs the override");
        assertTrue(out.get("addon/Panel").interfaces.isEmpty(), "classes without an override are left alone");
    }

    @Test
    void superCallsReachingTheGameMethodGetItsOldBehaviour() {
        ClassNode screen = newClass("addon/MyScreen", SCREEN);
        renderCallingSuper(screen, SCREEN);
        ClassNode sub = newClass("addon/SubScreen", "addon/MyScreen");
        renderCallingSuper(sub, "addon/MyScreen");
        Map<String, ClassNode> out = translate(screen, sub);
        MethodInsnNode toGame = (MethodInsnNode) insns(method(out.get("addon/MyScreen"), "render")).get(5);
        assertEquals(Opcodes.INVOKESTATIC, toGame.getOpcode());
        assertEquals("legacy/Gui", toGame.owner);
        assertEquals("screenRender", toGame.name);
        assertEquals("(L" + SCREEN + ";Lnet/minecraft/client/gui/GuiGraphics;IIF)V", toGame.desc);
        MethodInsnNode toAddon = (MethodInsnNode) insns(method(out.get("addon/SubScreen"), "render")).get(5);
        assertEquals(Opcodes.INVOKESPECIAL, toAddon.getOpcode(), "a super call reaching an addon override stays");
        assertEquals("addon/MyScreen", toAddon.owner);
    }

    @Test
    void implementRulesTakeAnExplicitHelperDescriptor() {
        ClassNode formula = newClass("addon/MyFormula", "java/lang/Object");
        formula.interfaces.add("legacy/IFormula");
        ClassNode item = newClass("addon/MyItem", ITEM);
        MethodVisitor mv = item.visitMethod(Opcodes.ACC_PUBLIC, "getModifiers", "(Lnet/minecraft/world/entity/EquipmentSlot;)I", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.ICONST_0);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, ClassNode> out = translate(formula, item);
        MethodInsnNode explicit = (MethodInsnNode) insns(method(out.get("addon/MyFormula"), "getUsedInputs")).get(1);
        assertEquals("(Ljava/lang/Object;)[Z", explicit.desc);
        MethodNode added = out.get("addon/MyItem").methods.stream().filter(m -> m.name.equals("getModifiers") && m.desc.equals("()I")).findFirst().orElseThrow();
        assertEquals("(Lnet/minecraft/world/item/Item;)I", ((MethodInsnNode) insns(added).get(1)).desc, "the if descriptor is not a helper descriptor");
    }

    @Test
    void movedPackagesCountWhenTheirModIsInstalled() {
        LegacyRules rules = LegacyRules.parse("moved old/mod/ new/mod/Main\n");
        assertTrue(rules.errors().isEmpty(), rules.errors().toString());
        assertTrue(rules.isMovedAway("old/mod/Thing", "new/mod/Main"::equals), "the mod is installed under its new code");
        assertFalse(rules.isMovedAway("old/mod/Thing", n -> false), "the mod is not installed: optional as before");
        assertFalse(rules.isMovedAway("other/mod/Thing", "new/mod/Main"::equals));
        assertFalse(LegacyRules.parse("moved old/mod new/mod/Main\n").errors().isEmpty(), "a package ends with /");
    }

    @Test
    void tcIntegrationsDragonsAndGhostSwordGoToCommunityEdition() {
        String iaf = "com/github/alexthe666/iceandfire/";
        ClassNode c = newClass("addon/Dragons", "java/lang/Object");
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "dragon", "(L" + ENTITY + ";)Z", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, iaf + "entity/EntityFireDragon");
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        mv = c.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "sword", "(L" + PLAYER + ";)V", null, null);
        mv.visitCode();
        mv.visitTypeInsn(Opcodes.NEW, iaf + "entity/EntityGhostSword");
        mv.visitInsn(Opcodes.DUP);
        mv.visitFieldInsn(Opcodes.GETSTATIC, iaf + "entity/IafEntityRegistry", "GHOST_SWORD", "Lnet/minecraftforge/registries/RegistryObject;");
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "net/minecraftforge/registries/RegistryObject", "get", "()Ljava/lang/Object;", false);
        mv.visitTypeInsn(Opcodes.CHECKCAST, "net/minecraft/world/entity/EntityType");
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitInsn(Opcodes.DCONST_1);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, iaf + "entity/EntityGhostSword", "<init>",
                "(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;L" + ENTITY + ";D)V", false);
        mv.visitInsn(Opcodes.POP);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, RemappedClass> in = new LinkedHashMap<>();
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(cw);
        ClassNode copy = new ClassNode();
        new ClassReader(cw.toByteArray()).accept(copy, 0);
        in.put(c.name, new RemappedClass(c.name, copy, Set.of(), cw.toByteArray()));
        byte[] bytes = new LegacyTranslator(LegacyRules.bundled(), LegacyRewriteTest::target).translate(in).classes().get("addon/Dragons");
        ClassNode out = new ClassNode();
        new ClassReader(bytes).accept(out, 0);
        assertEquals("com/iafenvoy/iceandfire/entity/FireDragonEntity", ((TypeInsnNode) insns(method(out, "dragon")).get(1)).desc);
        List<AbstractInsnNode> sword = insns(method(out, "sword"));
        assertFalse(sword.stream().anyMatch(i -> i.getOpcode() == Opcodes.NEW), "the ghost sword is made by a factory");
        MethodInsnNode type = (MethodInsnNode) sword.get(0);
        assertEquals("neotinkers/legacy/compat/iceandfire/GhostSwords", type.owner);
        assertEquals("()Lnet/neoforged/neoforge/registries/DeferredHolder;", type.desc);
        MethodInsnNode create = sword.stream().filter(i -> i instanceof MethodInsnNode m && m.name.equals("create"))
                .map(i -> (MethodInsnNode) i).findFirst().orElseThrow();
        assertEquals("(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;L" + ENTITY
                + ";D)Lcom/iafenvoy/iceandfire/entity/GhostSwordEntity;", create.desc);
    }

    @Test
    void iceAndFireCallsGoToCommunityEdition() {
        // the shapes of Tinkers' Compatibility's and Tinkers Innovation's Ice and Fire code, through the bundled rules
        String iaf = "com/github/alexthe666/iceandfire/";
        String rt = "neotinkers/legacy/compat/iceandfire/";
        ClassNode c = newClass("addon/IceFire", "java/lang/Object");
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "freeze",
                "(L" + ENTITY + ";L" + iaf + "entity/props/EntityData;I)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, iaf + "entity/props/EntityDataProvider", "getCapability",
                "(Lnet/minecraft/world/entity/Entity;)Lnet/minecraftforge/common/util/LazyOptional;", false);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitFieldInsn(Opcodes.GETFIELD, iaf + "entity/props/EntityData", "frozenData", "L" + iaf + "entity/props/FrozenData;");
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitVarInsn(Opcodes.ILOAD, 2);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, iaf + "entity/props/FrozenData", "setFrozen", "(L" + ENTITY + ";I)V", false);
        mv.visitFieldInsn(Opcodes.GETSTATIC, iaf + "IceAndFire", "PROXY", "L" + iaf + "CommonProxy;");
        mv.visitFieldInsn(Opcodes.GETSTATIC, iaf + "enums/EnumParticles", "Hydra", "L" + iaf + "enums/EnumParticles;");
        for (int i = 0; i < 6; i++) {
            mv.visitInsn(Opcodes.DCONST_0);
        }
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, iaf + "CommonProxy", "spawnParticle", "(L" + iaf + "enums/EnumParticles;DDDDDD)V", false);
        mv.visitFieldInsn(Opcodes.GETSTATIC, iaf + "misc/IafSoundRegistry", "AMPHITHERE_GUST", "Lnet/minecraft/sounds/SoundEvent;");
        mv.visitInsn(Opcodes.POP);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        // Tinkers Innovation's Petrified modifier
        mv = c.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "petrify", "(L" + ENTITY + ";)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, iaf + "misc/IafDamageRegistry", "causeGorgonDamage",
                "(Lnet/minecraft/world/entity/Entity;)L" + iaf + "misc/IafDamageRegistry$CustomEntityDamageSource;", false);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, iaf + "entity/EntityStoneStatue", "buildStatueEntity",
                "(L" + ENTITY + ";)L" + iaf + "entity/EntityStoneStatue;", false);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, iaf + "entity/util/DragonUtils", "isAlive", "(L" + ENTITY + ";)Z", false);
        mv.visitInsn(Opcodes.POP);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        Map<String, RemappedClass> in = new LinkedHashMap<>();
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(cw);
        ClassNode copy = new ClassNode();
        new ClassReader(cw.toByteArray()).accept(copy, 0);
        in.put(c.name, new RemappedClass(c.name, copy, Set.of(), cw.toByteArray()));
        LegacyRules rules = LegacyRules.bundled();
        assertTrue(rules.errors().isEmpty(), rules.errors().toString());
        byte[] bytes = new LegacyTranslator(rules, LegacyRewriteTest::target).translate(in).classes().get("addon/IceFire");
        ClassNode out = new ClassNode();
        new ClassReader(bytes).accept(out, 0);

        assertEquals("(L" + ENTITY + ";L" + rt + "EntityData;I)V", method(out, "freeze").desc);
        List<AbstractInsnNode> freeze = insns(method(out, "freeze"));
        MethodInsnNode cap = (MethodInsnNode) freeze.get(1);
        assertEquals(rt + "EntityDataProvider", cap.owner);
        assertEquals("(Lnet/minecraft/world/entity/Entity;)Lneotinkers/legacy/forge/common/util/LazyOptional;", cap.desc);
        FieldInsnNode data = (FieldInsnNode) freeze.get(4);
        assertEquals(rt + "EntityData", data.owner);
        assertEquals("L" + rt + "FrozenData;", data.desc);
        assertEquals(rt + "FrozenData", ((MethodInsnNode) freeze.get(7)).owner);
        assertEquals(rt + "IceAndFire", ((FieldInsnNode) freeze.get(8)).owner);
        assertEquals("L" + rt + "CommonProxy;", ((FieldInsnNode) freeze.get(8)).desc);
        assertEquals(rt + "EnumParticles", ((FieldInsnNode) freeze.get(9)).owner);
        MethodInsnNode particle = (MethodInsnNode) freeze.get(16);
        assertEquals(rt + "CommonProxy", particle.owner);
        assertEquals("(L" + rt + "EnumParticles;DDDDDD)V", particle.desc);
        assertEquals(rt + "IafSoundRegistry", ((FieldInsnNode) freeze.get(17)).owner);

        List<AbstractInsnNode> petrify = insns(method(out, "petrify"));
        MethodInsnNode gorgon = (MethodInsnNode) petrify.get(1);
        assertEquals("com/iafenvoy/iceandfire/registry/IafDamageTypes", gorgon.owner);
        assertEquals("(Lnet/minecraft/world/entity/Entity;)Lcom/iafenvoy/iceandfire/registry/IafDamageTypes$CustomEntityDamageSource;", gorgon.desc);
        MethodInsnNode statue = (MethodInsnNode) petrify.get(4);
        assertEquals("com/iafenvoy/iceandfire/entity/StoneStatueEntity", statue.owner);
        assertEquals("(L" + ENTITY + ";)Lcom/iafenvoy/iceandfire/entity/StoneStatueEntity;", statue.desc);
        MethodInsnNode alive = (MethodInsnNode) petrify.get(7);
        assertEquals("com/iafenvoy/iceandfire/entity/util/dragon/DragonUtils", alive.owner);
        assertEquals("isAlive", alive.name);
    }

    @Test
    void tinkersSpellbooksShapes() {
        // Tinkers' Spellbooks: its generated spellbook sprites, lectern placing and the Iron's Spells members that moved
        String atlas = "net/minecraft/client/renderer/texture/atlas/";
        String contents = "net/minecraft/client/renderer/texture/SpriteContents";
        String anim = "net/minecraft/client/resources/metadata/animation/";
        String irons = "io/redspace/ironsspellbooks/";
        ClassNode c = newClass("addon/Supplier", "java/lang/Object");
        c.interfaces.add(atlas + "SpriteSource$SpriteSupplier");
        MethodVisitor mv = c.visitMethod(Opcodes.ACC_PUBLIC, "get", "()L" + contents + ";", null, null);
        mv.visitCode();
        mv.visitTypeInsn(Opcodes.NEW, contents);
        mv.visitInsn(Opcodes.DUP);
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, contents, "<init>", "(L" + RL + ";L" + anim + "FrameSize;Lcom/mojang/blaze3d/platform/NativeImage;L" + anim + "AnimationMetadataSection;)V", false);
        mv.visitInsn(Opcodes.ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        mv = c.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "calls", "(L" + ENTITY + ";Lnet/minecraft/server/level/ServerPlayer;L" + atlas + "SpriteResourceLoader;)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        for (int i = 0; i < 4; i++) {
            mv.visitInsn(Opcodes.ACONST_NULL);
        }
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "net/minecraft/world/level/block/LecternBlock", "tryPlaceBook",
                "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;L" + STACK + ";)Z", false);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, irons + "setup/PacketDistributor", "sendToPlayer", "(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/Object;)V", false);
        mv.visitFieldInsn(Opcodes.GETSTATIC, irons + "render/StaffArmPose", "STAFF_ARM_POS", "Lnet/minecraft/client/model/HumanoidModel$ArmPose;");
        mv.visitInsn(Opcodes.POP);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        Map<String, RemappedClass> in = new LinkedHashMap<>();
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(cw);
        ClassNode copy = new ClassNode();
        new ClassReader(cw.toByteArray()).accept(copy, 0);
        in.put(c.name, new RemappedClass(c.name, copy, Set.of(), cw.toByteArray()));
        LegacyRules rules = LegacyRules.bundled();
        assertTrue(rules.errors().isEmpty(), rules.errors().toString());
        byte[] bytes = new LegacyTranslator(rules, LegacyRewriteTest::target).translate(in).classes().get("addon/Supplier");
        ClassNode out = new ClassNode();
        new ClassReader(bytes).accept(out, 0);

        // 1.21.1 suppliers are functions of the sprite loader: apply(Object) reaches the addon's get()
        MethodNode apply = method(out, "apply");
        assertEquals("(Ljava/lang/Object;)Ljava/lang/Object;", apply.desc);
        assertTrue(insns(apply).stream().anyMatch(i -> i instanceof MethodInsnNode m && m.name.equals("get") && m.owner.equals("addon/Supplier")));
        MethodInsnNode sprite = (MethodInsnNode) insns(method(out, "get")).stream().filter(i -> i instanceof MethodInsnNode).findFirst().orElseThrow();
        assertEquals("neotinkers/legacy/mc/client/LegacySprites", sprite.owner);
        assertEquals("contents", sprite.name);

        MethodNode calls = method(out, "calls");
        assertEquals("(L" + ENTITY + ";Lnet/minecraft/server/level/ServerPlayer;L" + atlas + "SpriteSourceList;)V", calls.desc);
        List<AbstractInsnNode> list = insns(calls);
        assertEquals("neotinkers/legacy/mc/LegacyBlocks", ((MethodInsnNode) list.get(5)).owner);
        assertEquals("neotinkers/legacy/compat/IronsSpells", ((MethodInsnNode) list.get(9)).owner);
        MethodInsnNode pose = (MethodInsnNode) list.get(10);
        assertEquals("neotinkers/legacy/compat/IronsSpellsClient", pose.owner);
        assertEquals("()Lnet/minecraft/client/model/HumanoidModel$ArmPose;", pose.desc);
    }
}
