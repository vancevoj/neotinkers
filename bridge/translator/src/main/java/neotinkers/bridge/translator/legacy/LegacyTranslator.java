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
        LegacyRewriter rewriter = new LegacyRewriter(rules, hierarchy, nodes);
        Remapper types = new Remapper() {
            @Override
            public String map(String internalName) {
                return rules.mapType(internalName);
            }
        };
        Map<String, byte[]> out = new LinkedHashMap<>();
        int rewritten = 0;
        for (ClassNode c : nodes.values()) {
            boolean changed = rewriter.rewrite(c);
            if (changed) {
                rewritten++;
            }
            ClassWriter cw = changed ? new FrameWriter(hierarchy) : new ClassWriter(0);
            c.accept(new ClassRemapper(cw, types));
            out.put(rules.mapType(c.name), cw.toByteArray());
        }
        return new Result(out, rewriter.counts(), rewriter.problems(), rewritten);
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
