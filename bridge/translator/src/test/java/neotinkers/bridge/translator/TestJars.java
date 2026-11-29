package neotinkers.bridge.translator;

import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Builds synthetic class files and jars for tests (nothing here is ever loaded as a class). */
public final class TestJars {
    private TestJars() {
    }

    /** A class with a public no-arg constructor; {@code body} adds members. */
    public static byte[] cls(int access, String name, String superName, String[] interfaces, Consumer<ClassWriter> body) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, access, name, null, superName, interfaces);
        if ((access & Opcodes.ACC_INTERFACE) == 0) {
            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
            mv.visitCode();
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "<init>", "()V", false);
            mv.visitInsn(Opcodes.RETURN);
            mv.visitMaxs(0, 0);
            mv.visitEnd();
        }
        if (body != null) {
            body.accept(cw);
        }
        cw.visitEnd();
        return cw.toByteArray();
    }

    public static byte[] cls(String name, String superName, Consumer<ClassWriter> body) {
        return cls(Opcodes.ACC_PUBLIC, name, superName, null, body);
    }

    /** Adds a method whose body is produced by {@code code} (ending with the right return is the caller's job). */
    public static void method(ClassWriter cw, int access, String name, String desc, Consumer<MethodVisitor> code) {
        MethodVisitor mv = cw.visitMethod(access, name, desc, null, null);
        if ((access & Opcodes.ACC_ABSTRACT) == 0) {
            mv.visitCode();
            if (code != null) {
                code.accept(mv);
            }
            mv.visitMaxs(0, 0);
        }
        mv.visitEnd();
    }

    /** A method that only performs a call and returns void. */
    public static void caller(ClassWriter cw, String name, int opcode, String owner, String mname, String mdesc, boolean itf) {
        method(cw, Opcodes.ACC_PUBLIC, name, "()V", mv -> {
            if (opcode != Opcodes.INVOKESTATIC) {
                mv.visitInsn(Opcodes.ACONST_NULL);
            }
            int args = org.objectweb.asm.Type.getArgumentTypes(mdesc).length;
            for (int i = 0; i < args; i++) {
                mv.visitInsn(Opcodes.ACONST_NULL);
            }
            mv.visitMethodInsn(opcode, owner, mname, mdesc, itf);
            if (!mdesc.endsWith(")V")) {
                mv.visitInsn(Opcodes.POP);
            }
            mv.visitInsn(Opcodes.RETURN);
        });
    }

    /** Adds an invisible (CLASS retention) annotation with string values. */
    public static AnnotationVisitor annotation(ClassWriter cw, String desc) {
        return cw.visitAnnotation(desc, false);
    }

    public static byte[] zip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(bos)) {
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue());
                zos.closeEntry();
            }
        }
        return bos.toByteArray();
    }

    public static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    /** Small fluent map builder for jar entries. */
    public static final class Entries {
        private final Map<String, byte[]> map = new LinkedHashMap<>();

        public Entries put(String path, byte[] data) {
            map.put(path, data);
            return this;
        }

        public Entries put(String path, String text) {
            return put(path, utf8(text));
        }

        public Entries cls(byte[] bytes) {
            String name = new org.objectweb.asm.ClassReader(bytes).getClassName();
            return put(name + ".class", bytes);
        }

        public Map<String, byte[]> map() {
            return map;
        }

        public byte[] zip() throws IOException {
            return TestJars.zip(map);
        }
    }

    public static Entries entries() {
        return new Entries();
    }

    public static final String MODS_TOML = """
            modLoader="javafml"
            loaderVersion="[47,)"
            license="MIT"
            issueTrackerURL="https://example.invalid/issues"
            [[mods]]
            modId="testaddon"
            version="${file.jarVersion}"
            displayName="Test Addon"
            displayTest="MATCH_VERSION"
            description='''
            A test addon.
            '''
            [[dependencies.testaddon]]
                modId="forge"
                mandatory=true
                versionRange="[47,)"
                ordering="NONE"
                side="BOTH"
            [[dependencies.testaddon]]
                modId="minecraft"
                mandatory=true
                versionRange="[1.20.1,1.21)"
                ordering="NONE"
                side="BOTH"
            [[dependencies.testaddon]]
                modId="tconstruct"
                mandatory=true
                versionRange="[3.7,)"
                ordering="AFTER"
                side="BOTH"
            [[dependencies.testaddon]]
                modId="jei"
                mandatory=false
                versionRange="[15.2,16)"
                ordering="NONE"
                side="CLIENT"
            """;
}
