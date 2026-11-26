package neotinkers.bridge.translator;

import neotinkers.bridge.translator.classify.Classifier;
import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.mapping.SrgTable;
import neotinkers.bridge.translator.meta.TargetVersions;
import neotinkers.bridge.translator.remap.AddonRemapper;
import neotinkers.bridge.translator.verify.ClassSource;
import neotinkers.bridge.translator.verify.ForgeCoverage;
import neotinkers.bridge.translator.verify.MixinIssue;
import neotinkers.bridge.translator.verify.RefCategory;
import neotinkers.bridge.translator.verify.TargetClasspath;
import neotinkers.bridge.translator.verify.UnresolvedRef;
import neotinkers.bridge.translator.verify.Verifier;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifier, mixin checks and verdicts on synthetic 1.21.1 target classes and synthetic 1.20.1 addon classes. */
class VerifierTest {
    static final String ITEM = "net/minecraft/world/item/Item";
    static final String RL = "net/minecraft/resources/ResourceLocation";
    static final String TIER = "net/minecraft/world/item/Tier";
    static final String ENTITY = "net/minecraft/world/entity/Entity";
    static final String MODIFIER = "slimeknights/tconstruct/library/modifiers/Modifier";
    static TargetClasspath target;

    @BeforeAll
    static void target() throws Exception {
        Map<String, byte[]> t = new LinkedHashMap<>();
        t.put(ITEM, TestJars.cls(ITEM, "java/lang/Object", cw -> {
            TestJars.method(cw, Opcodes.ACC_PUBLIC, "getDescriptionId", "()Ljava/lang/String;", mv -> {
                mv.visitInsn(Opcodes.ACONST_NULL);
                mv.visitInsn(Opcodes.ARETURN);
            });
            TestJars.method(cw, Opcodes.ACC_PROTECTED, "onRemove", "()V", mv -> mv.visitInsn(Opcodes.RETURN));
            TestJars.method(cw, Opcodes.ACC_PUBLIC, "appendHoverText", "(Ljava/lang/Object;Ljava/lang/Object;)V", mv -> mv.visitInsn(Opcodes.RETURN));
        }));
        t.put(RL, TestJars.cls(RL, "java/lang/Object", cw -> {
            TestJars.method(cw, Opcodes.ACC_PRIVATE, "<init>", "(Ljava/lang/String;Ljava/lang/String;)V", mv -> mv.visitInsn(Opcodes.RETURN));
        }));
        t.put(TIER, TestJars.cls(Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, TIER, "java/lang/Object", null, cw ->
                TestJars.method(cw, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "getIncorrectBlocksForDrops", "()Ljava/lang/Object;", null)));
        t.put(ENTITY, TestJars.cls(ENTITY, "java/lang/Object", cw -> {
            cw.visitField(Opcodes.ACC_PUBLIC, "level", "Ljava/lang/Object;", null, null).visitEnd();
            TestJars.method(cw, Opcodes.ACC_PUBLIC, "baseTick", "()V", mv -> mv.visitInsn(Opcodes.RETURN));
            TestJars.method(cw, Opcodes.ACC_PUBLIC, "tick", "()V", mv -> {
                mv.visitVarInsn(Opcodes.ALOAD, 0);
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ENTITY, "baseTick", "()V", false);
                mv.visitInsn(Opcodes.RETURN);
            });
            TestJars.method(cw, Opcodes.ACC_PUBLIC, "notCalledHere", "()V", mv -> mv.visitInsn(Opcodes.RETURN));
        }));
        t.put("net/neoforged/neoforge/common/NeoForge", TestJars.cls("net/neoforged/neoforge/common/NeoForge", "java/lang/Object", cw ->
                cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "EVENT_BUS", "Lnet/neoforged/bus/api/IEventBus;", null, null).visitEnd()));
        t.put("net/neoforged/bus/api/IEventBus", TestJars.cls(Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT,
                "net/neoforged/bus/api/IEventBus", "java/lang/Object", null, null));
        t.put(MODIFIER, TestJars.cls(MODIFIER, "java/lang/Object", cw ->
                TestJars.method(cw, Opcodes.ACC_PUBLIC, "getDisplayName", "()Ljava/lang/String;", mv -> {
                    mv.visitInsn(Opcodes.ACONST_NULL);
                    mv.visitInsn(Opcodes.ARETURN);
                })));
        target = TargetClasspath.builder().addSource(ClassSource.memory("mc-test", t), TargetClasspath.Role.MINECRAFT).build();
    }

    @AfterAll
    static void close() throws Exception {
        target.close();
    }

    static final SrgTable TABLE = new SrgTable(Map.of("m_7373_", "appendHoverText"), new SrgTable.Stats(0, 1, 0, 0, List.of(), "test"));

    static JarModel addon() throws Exception {
        byte[] main = TestJars.cls("com/x/Main", "java/lang/Object", cw -> {
            TestJars.caller(cw, "ok", Opcodes.INVOKEVIRTUAL, ITEM, "getDescriptionId", "()Ljava/lang/String;", false);
            TestJars.caller(cw, "missing", Opcodes.INVOKEVIRTUAL, ITEM, "getName", "()Ljava/lang/String;", false);
            TestJars.caller(cw, "changed", Opcodes.INVOKEVIRTUAL, ITEM, "getDescriptionId", "(I)Ljava/lang/String;", false);
            TestJars.caller(cw, "tinkers", Opcodes.INVOKEVIRTUAL, MODIFIER, "getOldThing", "()V", false);
            TestJars.caller(cw, "foreign", Opcodes.INVOKESTATIC, "com/other/Mod", "foo", "()V", false);
            TestJars.caller(cw, "fml", Opcodes.INVOKESTATIC, "net/minecraftforge/fml/javafmlmod/FMLJavaModLoadingContext", "get",
                    "()Lnet/minecraftforge/fml/javafmlmod/FMLJavaModLoadingContext;", false);
            TestJars.method(cw, Opcodes.ACC_PUBLIC, "bus", "()V", mv -> {
                mv.visitFieldInsn(Opcodes.GETSTATIC, "net/minecraftforge/common/MinecraftForge", "EVENT_BUS", "Lnet/minecraftforge/eventbus/api/IEventBus;");
                mv.visitInsn(Opcodes.POP);
                mv.visitTypeInsn(Opcodes.NEW, RL);
                mv.visitInsn(Opcodes.DUP);
                mv.visitLdcInsn("a");
                mv.visitLdcInsn("b");
                mv.visitMethodInsn(Opcodes.INVOKESPECIAL, RL, "<init>", "(Ljava/lang/String;Ljava/lang/String;)V", false);
                mv.visitInsn(Opcodes.POP);
                mv.visitInsn(Opcodes.RETURN);
            });
            // datagen entry point: everything only reachable from here is not a runtime break
            TestJars.method(cw, Opcodes.ACC_PUBLIC, "gather", "(Lnet/minecraftforge/data/event/GatherDataEvent;)V", mv -> {
                mv.visitVarInsn(Opcodes.ALOAD, 0);
                mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "com/x/Main", "helper", "()V", false);
                mv.visitInsn(Opcodes.RETURN);
            });
            TestJars.method(cw, Opcodes.ACC_PRIVATE, "helper", "()V", mv -> {
                mv.visitInsn(Opcodes.ACONST_NULL);
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ITEM, "datagenOnly", "()V", false);
                mv.visitInsn(Opcodes.RETURN);
            });
        });
        byte[] block = TestJars.cls("com/x/MyBlock", ITEM, cw -> {
            TestJars.method(cw, Opcodes.ACC_PUBLIC, "m_7373_", "(Ljava/lang/Object;)V", mv -> mv.visitInsn(Opcodes.RETURN));
            TestJars.method(cw, Opcodes.ACC_PUBLIC, "calls", "()V", mv -> {
                mv.visitVarInsn(Opcodes.ALOAD, 0);
                mv.visitMethodInsn(Opcodes.INVOKESPECIAL, ITEM, "onRemove", "()V", false);
                mv.visitVarInsn(Opcodes.ALOAD, 0);
                mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "com/x/MyBlock", "onRemove", "()V", false);
                mv.visitInsn(Opcodes.RETURN);
            });
            TestJars.caller(cw, "otherInstance", Opcodes.INVOKEVIRTUAL, ITEM, "onRemove", "()V", false);
        });
        byte[] tier = TestJars.cls(Opcodes.ACC_PUBLIC, "com/x/MyTier", "java/lang/Object", new String[]{TIER}, null);
        byte[] dg = TestJars.cls("com/x/datagen/Recipes", "java/lang/Object", cw ->
                TestJars.caller(cw, "gen", Opcodes.INVOKEVIRTUAL, ITEM, "gone", "()V", false));
        return JarModel.fromBytes("addon.jar", TestJars.entries()
                .put("META-INF/mods.toml", TestJars.MODS_TOML)
                .cls(main).cls(block).cls(tier).cls(dg)
                .zip());
    }

    static UnresolvedRef find(List<UnresolvedRef> refs, String name) {
        return refs.stream().filter(r -> name.equals(r.name())).findFirst().orElse(null);
    }

    @Test
    void categorisesEveryKindOfBreak() throws Exception {
        JarModel jar = addon();
        Verifier.Result v = new Verifier(target).verify(jar, new AddonRemapper(TABLE).remap(jar));
        List<UnresolvedRef> refs = v.refs();

        assertTrue(refs.stream().noneMatch(r -> "getDescriptionId".equals(r.name()) && "()Ljava/lang/String;".equals(r.desc())),
                "a call that still links must not be reported");
        UnresolvedRef missing = find(refs, "getName");
        assertEquals(UnresolvedRef.Kind.MISSING_MEMBER, missing.kind());
        assertEquals(RefCategory.A_MINECRAFT, missing.category());
        assertTrue(missing.runtime());

        UnresolvedRef changed = refs.stream().filter(r -> "getDescriptionId".equals(r.name())).findFirst().orElseThrow();
        assertEquals(UnresolvedRef.Kind.SIGNATURE_CHANGED, changed.kind());
        assertTrue(changed.detail().contains("()Ljava/lang/String;"));

        UnresolvedRef ctor = refs.stream().filter(r -> "<init>".equals(r.name()) && RL.equals(r.owner())).findFirst().orElseThrow();
        assertEquals(UnresolvedRef.Kind.INACCESSIBLE, ctor.kind());

        assertEquals(RefCategory.C_TINKERS, find(refs, "getOldThing").category());
        assertEquals(RefCategory.D_FOREIGN, find(refs, "foo").category());

        UnresolvedRef bus = find(refs, "EVENT_BUS");
        assertEquals(RefCategory.B_FORGE, bus.category());
        assertEquals(ForgeCoverage.Level.RENAME, bus.shim(), "MinecraftForge.EVENT_BUS maps onto NeoForge.EVENT_BUS");
        UnresolvedRef fml = refs.stream().filter(r -> "get".equals(r.name())).findFirst().orElseThrow();
        assertEquals(ForgeCoverage.Level.EMULATION_P3, fml.shim());

        // datagen: the GatherDataEvent handler's private helper and the datagen package
        assertFalse(find(refs, "datagenOnly").runtime());
        assertFalse(find(refs, "gone").runtime());
        assertEquals(1, v.datagenClasses());

        // protected: super call and call on own type are fine, call on another Item instance is not
        List<UnresolvedRef> onRemove = refs.stream().filter(r -> "onRemove".equals(r.name())).toList();
        assertEquals(1, onRemove.size(), onRemove.toString());
        assertEquals(UnresolvedRef.Kind.INACCESSIBLE, onRemove.get(0).kind());
        assertTrue(onRemove.get(0).example().contains("otherInstance"));

        UnresolvedRef lost = refs.stream().filter(r -> r.kind() == UnresolvedRef.Kind.LOST_OVERRIDE).findFirst().orElseThrow();
        assertEquals("appendHoverText", lost.name());
        assertTrue(lost.detail().contains("(Ljava/lang/Object;Ljava/lang/Object;)V"));

        UnresolvedRef abs = refs.stream().filter(r -> r.kind() == UnresolvedRef.Kind.UNIMPLEMENTED_ABSTRACT).findFirst().orElseThrow();
        assertEquals("getIncorrectBlocksForDrops", abs.name());
        assertEquals(TIER, abs.owner());
    }

    static JarModel mixinAddon() throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "com/x/mixin/EntityMixin", null, "java/lang/Object", null);
        AnnotationVisitor mix = cw.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        AnnotationVisitor vals = mix.visitArray("value");
        vals.visit(null, Type.getObjectType(ENTITY));
        vals.visitEnd();
        mix.visitEnd();
        FieldVisitor shadow = cw.visitField(Opcodes.ACC_PRIVATE, "oldField", "I", null, null);
        shadow.visitAnnotation("Lorg/spongepowered/asm/mixin/Shadow;", false).visitEnd();
        shadow.visitEnd();
        FieldVisitor shadowOk = cw.visitField(Opcodes.ACC_PUBLIC, "level", "Ljava/lang/Object;", null, null);
        shadowOk.visitAnnotation("Lorg/spongepowered/asm/mixin/Shadow;", false).visitEnd();
        shadowOk.visitEnd();
        inject(cw, "good", "tick", "Lnet/minecraft/world/entity/Entity;baseTick()V");
        inject(cw, "gone", "removedMethod", null);
        inject(cw, "unresolved", "tick", "Lnet/minecraft/world/entity/Entity;neverExisted()V");
        inject(cw, "notInBody", "tick", "Lnet/minecraft/world/entity/Entity;notCalledHere()V");
        cw.visitEnd();
        return JarModel.fromBytes("mixins.jar", TestJars.entries()
                .put("META-INF/mods.toml", TestJars.MODS_TOML)
                .put("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\nMixinConfigs: x.mixins.json\n")
                .put("x.mixins.json", "{\"package\":\"com.x.mixin\",\"mixins\":[\"EntityMixin\",\"MissingMixin\"],\"injectors\":{\"defaultRequire\":1}}")
                .cls(cw.toByteArray())
                .zip());
    }

    static void inject(ClassWriter cw, String name, String method, String atTarget) {
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PRIVATE, name, "()V", null, null);
        AnnotationVisitor inj = mv.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Inject;", false);
        AnnotationVisitor m = inj.visitArray("method");
        m.visit(null, method);
        m.visitEnd();
        AnnotationVisitor ats = inj.visitArray("at");
        AnnotationVisitor at = ats.visitAnnotation(null, "Lorg/spongepowered/asm/mixin/injection/At;");
        at.visit("value", atTarget == null ? "HEAD" : "INVOKE");
        if (atTarget != null) {
            at.visit("target", atTarget);
        }
        at.visitEnd();
        ats.visitEnd();
        inj.visitEnd();
        mv.visitCode();
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 1);
        mv.visitEnd();
    }

    @Test
    void validatesMixinsAgainstTargetBytecode() throws Exception {
        JarModel jar = mixinAddon();
        Verifier.Result v = new Verifier(target).verify(jar, new AddonRemapper(TABLE).remap(jar));
        Map<MixinIssue.Kind, MixinIssue> byKind = new LinkedHashMap<>();
        for (MixinIssue i : v.mixins()) {
            byKind.putIfAbsent(i.kind(), i);
        }
        assertEquals(Set.of(MixinIssue.Kind.MIXIN_CLASS_MISSING, MixinIssue.Kind.SHADOW_MISSING, MixinIssue.Kind.TARGET_METHOD_MISSING,
                MixinIssue.Kind.AT_TARGET_UNRESOLVED, MixinIssue.Kind.AT_TARGET_NOT_IN_METHOD), byKind.keySet(), v.mixins().toString());
        assertEquals("oldField:I", byKind.get(MixinIssue.Kind.SHADOW_MISSING).selector());
        assertEquals("removedMethod", byKind.get(MixinIssue.Kind.TARGET_METHOD_MISSING).selector());
        assertEquals(MixinIssue.Severity.FATAL, byKind.get(MixinIssue.Kind.AT_TARGET_NOT_IN_METHOD).severity());
        assertEquals(RefCategory.A_MINECRAFT, byKind.get(MixinIssue.Kind.AT_TARGET_UNRESOLVED).category());
        assertTrue(v.mixinClasses().contains("com/x/mixin/EntityMixin"));
    }

    @Test
    void checkerTiersAndVerdicts() throws Exception {
        AddonChecker checker = new AddonChecker(TABLE, target, TargetVersions.of("tc", "mantle"));
        AddonReport broken = checker.check(addon(), Set.of());
        assertEquals(Classifier.Verdict.PROVEN_BROKEN, broken.verdict());
        assertEquals(AddonReport.TinkersDependency.REQUIRED, broken.tinkersDependency());
        assertEquals(Classifier.Tier.B, broken.tier());
        assertNotNull(broken.neoforgeModsToml());

        AddonReport mixins = checker.check(mixinAddon(), Set.of());
        assertEquals(Classifier.Tier.D, mixins.tier());
        assertEquals("mixins into Minecraft/Forge", mixins.dKind());
        assertEquals(Classifier.Verdict.PROVEN_BROKEN, mixins.verdict());

        JarModel dataOnly = JarModel.fromBytes("data.jar", TestJars.entries()
                .put("META-INF/mods.toml", TestJars.MODS_TOML.replace("modId=\"jei\"", "modId=\"jei_unused\""))
                .put("data/x/recipes/a.json", "{\"type\":\"minecraft:smelting\",\"ingredient\":{\"item\":\"x:a\"},\"result\":\"x:b\"}")
                .zip());
        AddonReport data = checker.check(dataOnly, Set.of());
        assertEquals(Classifier.Tier.A, data.tier());
        assertEquals(Classifier.Verdict.WORKS_AS_IS, data.verdict(), data.verdictReasons().toString());

        byte[] shimOnly = TestJars.cls("com/y/Mod", "java/lang/Object", cw -> TestJars.method(cw, Opcodes.ACC_PUBLIC, "bus", "()V", mv -> {
            mv.visitFieldInsn(Opcodes.GETSTATIC, "net/minecraftforge/common/MinecraftForge", "EVENT_BUS", "Lnet/minecraftforge/eventbus/api/IEventBus;");
            mv.visitInsn(Opcodes.POP);
            mv.visitInsn(Opcodes.RETURN);
        }));
        JarModel shims = JarModel.fromBytes("shim.jar", TestJars.entries().put("META-INF/mods.toml", TestJars.MODS_TOML).cls(shimOnly)
                .cls(TestJars.cls("com/y/Other", "java/lang/Object", null)).cls(TestJars.cls("com/y/Third", "java/lang/Object", null)).zip());
        AddonReport s = checker.check(shims, Set.of());
        assertEquals(Classifier.Verdict.NEEDS_SHIMS, s.verdict(), s.verdictReasons().toString());
        assertEquals(Map.of("RENAME", 1), s.shimsNeeded());

        JarModel needsOther = JarModel.fromBytes("other.jar", TestJars.entries()
                .put("META-INF/mods.toml", TestJars.MODS_TOML.replace("mandatory=false", "mandatory=true"))
                .zip());
        AddonReport o = checker.check(needsOther, Set.of());
        assertEquals(List.of("jei"), o.missingMods());
        assertEquals(Classifier.Verdict.NEEDS_OTHER_MOD, o.verdict());
    }
}
