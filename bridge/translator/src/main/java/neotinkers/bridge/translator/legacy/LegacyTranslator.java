package neotinkers.bridge.translator.legacy;

import neotinkers.bridge.translator.remap.RemappedClass;
import neotinkers.bridge.translator.verify.ClassInfo;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.function.Function;

/**
 * Turns SRG-remapped addon classes (Mojang 1.20.1 names, Forge types) into classes for NeoForge 21.1 and Minecraft
 * 1.21.1: {@link LegacyRewriter} member rules first, then the type renames. Classes the rewriter changed get fresh
 * stack map frames, computed from {@link Hierarchy} so no class is ever loaded.
 */
public final class LegacyTranslator {
    /** Output of one jar. {@code classes} maps final internal names to class bytes. */
    public record Result(Map<String, byte[]> classes, Map<String, Integer> counts, List<String> problems, int rewrittenClasses) {
    }

    private final LegacyRules rules;
    private final Function<String, Hierarchy.Node> target;
    private java.util.function.BiPredicate<String, String> declaresMethod = (cls, method) -> false;
    private java.util.function.BiPredicate<String, org.objectweb.asm.tree.MethodNode> stub = (cls, method) -> false;
    private Function<String, List<String>> methodsOf = cls -> List.of();
    private Map<String, Map<String, String>> refmap = new HashMap<>();

    /** Method names and descriptors (final) declared by a class outside the addon, for mixin retargets. */
    public LegacyTranslator withMethodList(Function<String, List<String>> methodsOf) {
        this.methodsOf = methodsOf;
        return this;
    }

    /** Refmap entries by mixin class (key to selector), updated in place when selectors are translated. */
    public LegacyTranslator withRefmap(Map<String, Map<String, String>> refmap) {
        this.refmap = refmap;
        return this;
    }

    /**
     * Methods (addon class name before translation) whose body is replaced by a throw: data generation code, which
     * never runs in game but can still fail class verification on 1.21.1 (a 1.20.1 type that is no longer a subtype).
     */
    public LegacyTranslator withStubs(java.util.function.BiPredicate<String, org.objectweb.asm.tree.MethodNode> stub) {
        this.stub = stub;
        return this;
    }

    /** Lets mixin bridges know which target classes declare a hook themselves (final class name, name + descriptor). */
    public LegacyTranslator withMethodLookup(java.util.function.BiPredicate<String, String> declares) {
        this.declaresMethod = declares;
        return this;
    }

    /**
     * @param target final internal name to node for every class outside the addon (Minecraft, NeoForge, Tinkers,
     *               Mantle, the legacy runtime); JDK classes are looked up automatically when this returns null
     */
    public LegacyTranslator(LegacyRules rules, Function<String, Hierarchy.Node> target) {
        this.rules = rules;
        Map<String, Optional<Hierarchy.Node>> jdk = new HashMap<>();
        this.target = name -> {
            Hierarchy.Node n = target == null ? null : target.apply(name);
            return n != null ? n : jdk.computeIfAbsent(name, LegacyTranslator::jdkNode).orElse(null);
        };
    }

    /** Hierarchy node source backed by a verifier class lookup. */
    public static Function<String, Hierarchy.Node> nodes(Function<String, ClassInfo> lookup) {
        return name -> {
            ClassInfo ci = lookup.apply(name);
            return ci == null ? null : new Hierarchy.Node(ci.superName(), ci.interfaces(), ci.isInterface());
        };
    }

    public LegacyRules rules() {
        return rules;
    }

    public Result translate(Map<String, RemappedClass> classes) {
        Map<String, ClassNode> nodes = new LinkedHashMap<>();
        for (RemappedClass rc : classes.values()) {
            // work on a copy: the remapped tree may be shared with the verifier
            ClassNode copy = new ClassNode();
            rc.node().accept(copy);
            nodes.put(copy.name, copy);
        }
        Hierarchy hierarchy = new Hierarchy(nodes, rules, target);
        LegacyRewriter rewriter = new LegacyRewriter(rules, hierarchy, nodes).withMethodLookup(declaresMethod);
        Remapper types = new Remapper() {
            @Override
            public String map(String internalName) {
                return rules.mapType(internalName);
            }
        };
        Map<String, byte[]> out = new LinkedHashMap<>();
        int rewritten = 0;
        int stubbed = 0;
        Map<String, Integer> mixinCounts = new LinkedHashMap<>();
        LegacyMixins mixins = new LegacyMixins(rules, hierarchy, declaresMethod, methodsOf, refmap, mixinCounts);
        Set<String> registeringMods = registerSubscribersForgeStyle(nodes);
        for (ClassNode c : nodes.values()) {
            boolean mixinChanged = LegacyMixins.isMixin(c) && mixins.rewrite(c);
            boolean stubs = false;
            for (org.objectweb.asm.tree.MethodNode m : c.methods) {
                // static initializers stay: runtime code may read constants of a data generation class
                if (m.instructions != null && m.instructions.size() > 0 && !m.name.equals("<clinit>") && stub.test(c.name, m)) {
                    stubBody(m);
                    stubs = true;
                    stubbed++;
                }
            }
            boolean changed = rewriter.rewrite(c) | stubs | mixinChanged | registeringMods.contains(c.name);
            if (changed) {
                rewritten++;
            }
            ClassWriter cw = changed ? new FrameWriter(hierarchy) : new ClassWriter(0);
            try {
                c.accept(new ClassRemapper(cw, types));
            } catch (RuntimeException e) {
                throw new IllegalStateException("writing translated class " + c.name + " failed", e);
            }
            out.put(rules.mapType(c.name), cw.toByteArray());
        }
        Map<String, Integer> counts = new LinkedHashMap<>(rewriter.counts());
        mixinCounts.forEach((k, v) -> counts.merge(k, v, Integer::sum));
        if (stubbed > 0) {
            counts.put("data generation method stubbed", stubbed);
        }
        return new Result(out, counts, rewriter.problems(), rewritten);
    }

    private static final String FORGE_SUBSCRIBER = "Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;";
    private static final String FORGE_MOD = "Lnet/minecraftforge/fml/common/Mod;";

    /**
     * Forge registered an {@code @Mod.EventBusSubscriber} class through its public methods only; NeoForge reads every
     * declared method, so a private helper naming a class of a mod that is not installed (an optional integration)
     * stopped the game. The annotation is taken off and the mod's constructor registers the class through the runtime,
     * the Forge way. Returns the {@code @Mod} classes that were changed (none when the addon has no single one).
     */
    static Set<String> registerSubscribersForgeStyle(Map<String, ClassNode> nodes) {
        ClassNode mod = null;
        for (ClassNode c : nodes.values()) {
            if (annotation(c, FORGE_MOD) != null) {
                if (mod != null) {
                    return Set.of();
                }
                mod = c;
            }
        }
        if (mod == null) {
            return Set.of();
        }
        org.objectweb.asm.tree.InsnList calls = new org.objectweb.asm.tree.InsnList();
        for (ClassNode c : nodes.values()) {
            org.objectweb.asm.tree.AnnotationNode a = annotation(c, FORGE_SUBSCRIBER);
            if (a == null || (c.access & Opcodes.ACC_INTERFACE) != 0) {
                continue;
            }
            boolean modBus = false;
            int dists = 3;
            if (a.values != null) {
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    Object v = a.values.get(i + 1);
                    if ("bus".equals(a.values.get(i)) && v instanceof String[] e) {
                        modBus = "MOD".equals(e[1]);
                    } else if ("value".equals(a.values.get(i)) && v instanceof java.util.List<?> list) {
                        dists = 0;
                        for (Object o : list) {
                            if (o instanceof String[] e) {
                                dists |= "CLIENT".equals(e[1]) ? 1 : 2;
                            }
                        }
                    }
                }
            }
            if (c.visibleAnnotations != null) {
                c.visibleAnnotations.remove(a);
            }
            if (c.invisibleAnnotations != null) {
                c.invisibleAnnotations.remove(a);
            }
            calls.add(new org.objectweb.asm.tree.LdcInsnNode(org.objectweb.asm.Type.getObjectType(mod.name)));
            calls.add(new org.objectweb.asm.tree.LdcInsnNode(c.name.replace('/', '.')));
            calls.add(new org.objectweb.asm.tree.InsnNode(modBus ? Opcodes.ICONST_1 : Opcodes.ICONST_0));
            calls.add(new org.objectweb.asm.tree.LdcInsnNode(dists));
            calls.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKESTATIC, "neotinkers/legacy/forge/eventbus/LegacyEvents",
                    "subscribe", "(Ljava/lang/Class;Ljava/lang/String;ZI)V", false));
        }
        if (calls.size() == 0) {
            return Set.of();
        }
        // at the end of every constructor that calls the super constructor (not another constructor of the class)
        for (org.objectweb.asm.tree.MethodNode m : mod.methods) {
            if (!m.name.equals("<init>") || m.instructions == null || callsOwnConstructor(mod, m)) {
                continue;
            }
            for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.RETURN) {
                    org.objectweb.asm.tree.InsnList copy = new org.objectweb.asm.tree.InsnList();
                    for (org.objectweb.asm.tree.AbstractInsnNode call : calls.toArray()) {
                        copy.add(call.clone(java.util.Map.of()));
                    }
                    m.instructions.insertBefore(insn, copy);
                }
            }
        }
        return Set.of(mod.name);
    }

    private static boolean callsOwnConstructor(ClassNode c, org.objectweb.asm.tree.MethodNode m) {
        for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
            if (insn instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.name.equals("<init>")) {
                return mi.owner.equals(c.name);
            }
        }
        return false;
    }

    private static org.objectweb.asm.tree.AnnotationNode annotation(ClassNode c, String desc) {
        for (java.util.List<org.objectweb.asm.tree.AnnotationNode> list : java.util.Arrays.asList(c.visibleAnnotations, c.invisibleAnnotations)) {
            if (list != null) {
                for (org.objectweb.asm.tree.AnnotationNode a : list) {
                    if (a.desc.equals(desc)) {
                        return a;
                    }
                }
            }
        }
        return null;
    }

    /** {@code throw new UnsupportedOperationException(...)}: valid in constructors too (they may throw before super). */
    private static void stubBody(org.objectweb.asm.tree.MethodNode m) {
        org.objectweb.asm.tree.InsnList code = new org.objectweb.asm.tree.InsnList();
        code.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, "java/lang/UnsupportedOperationException"));
        code.add(new org.objectweb.asm.tree.InsnNode(Opcodes.DUP));
        code.add(new org.objectweb.asm.tree.LdcInsnNode("data generation of a Forge 1.20.1 addon does not run on the Neo Tinkers' addon bridge"));
        code.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/UnsupportedOperationException", "<init>", "(Ljava/lang/String;)V", false));
        code.add(new org.objectweb.asm.tree.InsnNode(Opcodes.ATHROW));
        m.instructions = code;
        m.tryCatchBlocks = new java.util.ArrayList<>();
        m.localVariables = null;
        m.visibleLocalVariableAnnotations = null;
        m.invisibleLocalVariableAnnotations = null;
        m.visibleTypeAnnotations = null;
        m.invisibleTypeAnnotations = null;
        m.maxStack = 3;
    }

    /** Frames computed against the hierarchy instead of by loading classes. */
    private static final class FrameWriter extends ClassWriter {
        private final Hierarchy hierarchy;

        FrameWriter(Hierarchy hierarchy) {
            super(ClassWriter.COMPUTE_FRAMES);
            this.hierarchy = hierarchy;
        }

        @Override
        protected String getCommonSuperClass(String type1, String type2) {
            return hierarchy.commonSuperClass(type1, type2);
        }
    }

    private static Optional<Hierarchy.Node> jdkNode(String name) {
        if (!(name.startsWith("java/") || name.startsWith("javax/") || name.startsWith("jdk/") || name.startsWith("sun/"))) {
            return Optional.empty();
        }
        try (InputStream in = ClassLoader.getSystemResourceAsStream(name + ".class")) {
            if (in == null) {
                return Optional.empty();
            }
            ClassReader cr = new ClassReader(in);
            return Optional.of(new Hierarchy.Node(cr.getSuperName(), List.of(cr.getInterfaces()),
                    (cr.getAccess() & Opcodes.ACC_INTERFACE) != 0));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }
}
