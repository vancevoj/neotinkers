package neotinkers.bridge.translator.verify;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Structural view of a class: name, supertypes, access and declared members. Immutable. */
public final class ClassInfo {
    private final String name;
    private final String superName;
    private final List<String> interfaces;
    private final int access;
    private final Map<String, MemberInfo> methods;
    private final Map<String, MemberInfo> fields;
    private final String source;

    /** A declared method or field. {@code key} is name + desc for methods, name + ':' + desc for fields. */
    public record MemberInfo(String owner, String name, String desc, int access) {
        public boolean isStatic() {
            return (access & Opcodes.ACC_STATIC) != 0;
        }

        public boolean isAbstract() {
            return (access & Opcodes.ACC_ABSTRACT) != 0;
        }

        public boolean isPrivate() {
            return (access & Opcodes.ACC_PRIVATE) != 0;
        }
    }

    public ClassInfo(String name, String superName, List<String> interfaces, int access,
                     Collection<MemberInfo> methods, Collection<MemberInfo> fields, String source) {
        this.name = name;
        this.superName = superName;
        this.interfaces = List.copyOf(interfaces);
        this.access = access;
        Map<String, MemberInfo> m = new LinkedHashMap<>();
        for (MemberInfo x : methods) {
            m.put(x.name() + x.desc(), x);
        }
        Map<String, MemberInfo> f = new LinkedHashMap<>();
        for (MemberInfo x : fields) {
            f.put(x.name() + ":" + x.desc(), x);
        }
        this.methods = Collections.unmodifiableMap(m);
        this.fields = Collections.unmodifiableMap(f);
        this.source = source;
    }

    public static ClassInfo of(ClassNode n, String source) {
        List<MemberInfo> ms = new ArrayList<>();
        for (MethodNode m : n.methods) {
            ms.add(new MemberInfo(n.name, m.name, m.desc, m.access));
        }
        List<MemberInfo> fs = new ArrayList<>();
        for (FieldNode f : n.fields) {
            fs.add(new MemberInfo(n.name, f.name, f.desc, f.access));
        }
        return new ClassInfo(n.name, n.superName, n.interfaces == null ? List.of() : n.interfaces, n.access, ms, fs, source);
    }

    /** Reads only the structure of a class file (no code), cheap enough for whole Minecraft jars. */
    public static ClassInfo read(byte[] bytes, String source) {
        List<MemberInfo> ms = new ArrayList<>();
        List<MemberInfo> fs = new ArrayList<>();
        String[] hdr = new String[2];
        List<String> ifs = new ArrayList<>();
        int[] acc = new int[1];
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                hdr[0] = name;
                hdr[1] = superName;
                acc[0] = access;
                if (interfaces != null) {
                    ifs.addAll(List.of(interfaces));
                }
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                fs.add(new MemberInfo(hdr[0], name, descriptor, access));
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                ms.add(new MemberInfo(hdr[0], name, descriptor, access));
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return new ClassInfo(hdr[0], hdr[1], ifs, acc[0], ms, fs, source);
    }

    public String name() {
        return name;
    }

    public String superName() {
        return superName;
    }

    public List<String> interfaces() {
        return interfaces;
    }

    public int access() {
        return access;
    }

    public boolean isInterface() {
        return (access & Opcodes.ACC_INTERFACE) != 0;
    }

    public boolean isAbstract() {
        return (access & Opcodes.ACC_ABSTRACT) != 0;
    }

    public boolean isFinal() {
        return (access & Opcodes.ACC_FINAL) != 0;
    }

    public boolean isPublic() {
        return (access & Opcodes.ACC_PUBLIC) != 0;
    }

    public MemberInfo method(String name, String desc) {
        return methods.get(name + desc);
    }

    public MemberInfo field(String name, String desc) {
        return fields.get(name + ":" + desc);
    }

    public Collection<MemberInfo> methods() {
        return methods.values();
    }

    public Collection<MemberInfo> fields() {
        return fields.values();
    }

    /** Where the class came from (jar file name, "addon", "jdk"). */
    public String source() {
        return source;
    }

    @Override
    public String toString() {
        return name + " (" + source + ")";
    }
}
