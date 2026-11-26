package neotinkers.bridge.translator.classify;

import neotinkers.bridge.translator.util.Names;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Constant pool level statistics of the ORIGINAL (un-remapped) class files, computed exactly like the survey's
 * {@code classfile.py} + {@code analyze.py}: external classes, member references (with the first external owner
 * for references made through the addon's own classes), annotation types, mixin classes and their targets.
 * Used for the tier, so the checker's tiers are directly comparable with the survey.
 */
public final class SurveyScan {
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";

    /** One parsed class. */
    private static final class Cls {
        String name;
        String superName;
        List<String> ifaces = new ArrayList<>();
        Set<String> classes = new LinkedHashSet<>();
        Set<List<String>> mrefs = new LinkedHashSet<>();
        Set<List<String>> frefs = new LinkedHashSet<>();
        Set<String> methodKeys = new HashSet<>();
        Set<String> fieldKeys = new HashSet<>();
        Set<String> memberDescs = new LinkedHashSet<>();
        Set<String> annTypes = new LinkedHashSet<>();
        boolean mixin;
        List<String> mixinTargets = new ArrayList<>();
    }

    private final Set<String> externalClasses;
    private final int mixinClasses;
    private final Map<String, Integer> mixinTargetsByNs;
    private final List<String> errors;

    private SurveyScan(Set<String> ext, int mixinClasses, Map<String, Integer> targets, List<String> errors) {
        this.externalClasses = ext;
        this.mixinClasses = mixinClasses;
        this.mixinTargetsByNs = targets;
        this.errors = errors;
    }

    /** Scans the original class files of an addon. */
    public static SurveyScan scan(Map<String, byte[]> classFiles) {
        Map<String, Cls> classes = new LinkedHashMap<>();
        List<String> errors = new ArrayList<>();
        for (Map.Entry<String, byte[]> e : classFiles.entrySet()) {
            try {
                Cls c = parse(e.getValue());
                classes.putIfAbsent(c.name, c);
            } catch (RuntimeException ex) {
                errors.add(e.getKey() + ": " + ex);
            }
        }
        Set<String> own = classes.keySet();
        Set<String> ext = new LinkedHashSet<>();
        for (Cls c : classes.values()) {
            for (String x : c.classes) {
                if (!own.contains(x)) {
                    ext.add(x);
                }
            }
            if (c.superName != null && !own.contains(c.superName)) {
                ext.add(c.superName);
            }
            for (String i : c.ifaces) {
                if (!own.contains(i)) {
                    ext.add(i);
                }
            }
            for (String d : c.memberDescs) {
                for (String x : Names.descClasses(d)) {
                    if (!own.contains(x)) {
                        ext.add(x);
                    }
                }
            }
            for (String a : c.annTypes) {
                if (!own.contains(a)) {
                    ext.add(a);
                }
            }
            for (List<String> r : c.mrefs) {
                memberRef(r, true, classes, ext);
            }
            for (List<String> r : c.frefs) {
                memberRef(r, false, classes, ext);
            }
        }
        ext.removeIf(x -> x == null || x.isEmpty() || x.startsWith("["));
        int mixins = 0;
        Map<String, Integer> targets = new TreeMap<>();
        for (Cls c : classes.values()) {
            if (!c.mixin) {
                continue;
            }
            mixins++;
            for (String t : c.mixinTargets) {
                targets.merge(Names.namespace(t), 1, Integer::sum);
            }
        }
        return new SurveyScan(ext, mixins, targets, errors);
    }

    private static void memberRef(List<String> r, boolean method, Map<String, Cls> classes, Set<String> ext) {
        String o = r.get(0);
        if (classes.containsKey(o)) {
            o = firstExternalOwner(o, r.get(1), r.get(2), method, classes);
            if (o == null) {
                return;
            }
        }
        ext.add(o);
        for (String x : Names.descClasses(r.get(2))) {
            if (!classes.containsKey(x)) {
                ext.add(x);
            }
        }
    }

    private static String firstExternalOwner(String owner, String name, String desc, boolean method, Map<String, Cls> classes) {
        Deque<String> q = new ArrayDeque<>();
        q.add(owner);
        Set<String> seen = new HashSet<>();
        while (!q.isEmpty()) {
            String c = q.poll();
            if (!seen.add(c)) {
                continue;
            }
            Cls cc = classes.get(c);
            if (cc == null) {
                return c;
            }
            if ((method ? cc.methodKeys : cc.fieldKeys).contains(name + desc)) {
                return null;
            }
            if (cc.superName != null) {
                q.add(cc.superName);
            }
            q.addAll(cc.ifaces);
        }
        return null;
    }

    private static Cls parse(byte[] bytes) {
        ClassReader cr = new ClassReader(bytes);
        Cls c = new Cls();
        char[] buf = new char[cr.getMaxStringLength()];
        for (int i = 1; i < cr.getItemCount(); i++) {
            int off = cr.getItem(i);
            if (off == 0) {
                continue;
            }
            int tag = cr.readByte(off - 1);
            switch (tag) {
                case 7 -> {
                    String n = cr.readUTF8(off, buf);
                    if (n.startsWith("[")) {
                        c.classes.addAll(Names.descClasses(n));
                    } else {
                        c.classes.add(n);
                    }
                }
                case 9, 10, 11 -> {
                    String owner = cr.readClass(off, buf);
                    int nat = cr.getItem(cr.readUnsignedShort(off + 2));
                    String name = cr.readUTF8(nat, buf);
                    String desc = cr.readUTF8(nat + 2, buf);
                    if (!owner.startsWith("[")) {
                        (tag == 9 ? c.frefs : c.mrefs).add(List.of(owner, name, desc));
                    }
                }
                case 16 -> c.classes.addAll(Names.descClasses(cr.readUTF8(off, buf)));
                case 17, 18 -> {
                    int nat = cr.getItem(cr.readUnsignedShort(off + 2));
                    c.classes.addAll(Names.descClasses(cr.readUTF8(nat + 2, buf)));
                }
                default -> {
                }
            }
        }
        cr.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                c.name = name;
                c.superName = superName;
                if (interfaces != null) {
                    c.ifaces.addAll(List.of(interfaces));
                }
            }

            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                c.annTypes.add(descriptor.substring(1, descriptor.length() - 1));
                if (descriptor.equals(MIXIN)) {
                    c.mixin = true;
                    return new AnnCollector(c.annTypes) {
                        @Override
                        public AnnotationVisitor visitArray(String name) {
                            AnnotationVisitor inner = super.visitArray(name);
                            return new AnnotationVisitor(Opcodes.ASM9, inner) {
                                @Override
                                public void visit(String n, Object value) {
                                    if ("value".equals(name) && value instanceof Type t) {
                                        Set<String> dc = Names.descClasses(t.getDescriptor());
                                        c.mixinTargets.addAll(dc.isEmpty() ? List.of(t.getDescriptor()) : dc);
                                    } else if ("targets".equals(name) && value instanceof String s) {
                                        c.mixinTargets.add(s.replace('.', '/'));
                                    }
                                    super.visit(n, value);
                                }
                            };
                        }

                        @Override
                        public void visit(String name, Object value) {
                            if ("value".equals(name) && value instanceof Type t) {
                                c.mixinTargets.addAll(Names.descClasses(t.getDescriptor()));
                            } else if ("targets".equals(name) && value instanceof String s) {
                                c.mixinTargets.add(s.replace('.', '/'));
                            }
                            super.visit(name, value);
                        }
                    };
                }
                return new AnnCollector(c.annTypes);
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                c.fieldKeys.add(name + descriptor);
                c.memberDescs.add(descriptor);
                return new FieldVisitor(Opcodes.ASM9) {
                    @Override
                    public AnnotationVisitor visitAnnotation(String d, boolean visible) {
                        c.annTypes.add(d.substring(1, d.length() - 1));
                        return new AnnCollector(c.annTypes);
                    }
                };
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                c.methodKeys.add(name + descriptor);
                c.memberDescs.add(descriptor);
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public AnnotationVisitor visitAnnotation(String d, boolean visible) {
                        c.annTypes.add(d.substring(1, d.length() - 1));
                        return new AnnCollector(c.annTypes);
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return c;
    }

    /** Collects nested annotation types and class valued elements, like {@code classfile.ann_types}. */
    private static class AnnCollector extends AnnotationVisitor {
        private final Set<String> out;

        AnnCollector(Set<String> out) {
            super(Opcodes.ASM9);
            this.out = out;
        }

        @Override
        public void visit(String name, Object value) {
            if (value instanceof Type t) {
                out.addAll(Names.descClasses(t.getDescriptor()));
            }
        }

        @Override
        public AnnotationVisitor visitAnnotation(String name, String descriptor) {
            out.add(descriptor.substring(1, descriptor.length() - 1));
            return new AnnCollector(out);
        }

        @Override
        public AnnotationVisitor visitArray(String name) {
            return new AnnCollector(out);
        }
    }

    public Set<String> externalClasses() {
        return externalClasses;
    }

    public int mixinClasses() {
        return mixinClasses;
    }

    public Map<String, Integer> mixinTargetsByNamespace() {
        return mixinTargetsByNs;
    }

    public List<String> errors() {
        return errors;
    }

    /** Number of distinct external classes in a survey namespace. */
    public int count(String namespace) {
        int n = 0;
        for (String c : externalClasses) {
            if (Names.namespace(c).equals(namespace)) {
                n++;
            }
        }
        return n;
    }

    public int clientClasses() {
        int n = 0;
        for (String c : externalClasses) {
            if (c.startsWith("net/minecraft/client/")) {
                n++;
            }
        }
        return n;
    }

    /** Survey FEATURES matching: exact name, or prefix when the pattern ends with '/'. */
    public boolean uses(String... patterns) {
        for (String c : externalClasses) {
            for (String p : patterns) {
                if (c.equals(p) || (p.endsWith("/") && c.startsWith(p))) {
                    return true;
                }
            }
        }
        return false;
    }
}
