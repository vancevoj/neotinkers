package neotinkers.bridge.translator.legacy;

import neotinkers.bridge.translator.verify.ClassSource;
import neotinkers.bridge.translator.verify.TargetClasspath;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FieldTypeFixerTest {
    private static final String HOLDER = "net/minecraft/core/Holder";
    private static final String DEFERRED = "net/neoforged/neoforge/registries/DeferredHolder";
    private static final String BLOCK = "net/neoforged/neoforge/registries/DeferredBlock";

    private static byte[] cls(String name, String superName, String[] interfaces, int access, String fieldName, String fieldDesc) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, access, name, null, superName, interfaces);
        if (fieldName != null) {
            cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, fieldName, fieldDesc, null, null).visitEnd();
        }
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] reader(String owner, String field) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "addon/Reader", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_STATIC, "read", "()Ljava/lang/Object;", null, null);
        mv.visitCode();
        mv.visitFieldInsn(Opcodes.GETSTATIC, owner, field, "L" + DEFERRED + ";");
        mv.visitInsn(Opcodes.ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    @Test
    void registryFieldsWithChangedTypesAreRead() throws Exception {
        Map<String, byte[]> t = new LinkedHashMap<>();
        t.put(HOLDER, cls(HOLDER, "java/lang/Object", null, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, null, null));
        t.put(DEFERRED, cls(DEFERRED, "java/lang/Object", new String[]{HOLDER}, Opcodes.ACC_PUBLIC, null, null));
        t.put(BLOCK, cls(BLOCK, DEFERRED, null, Opcodes.ACC_PUBLIC, null, null));
        // another mod's 1.21.1 registry classes: one field became DeferredBlock, one plain Holder
        t.put("other/Blocks", cls("other/Blocks", "java/lang/Object", null, Opcodes.ACC_PUBLIC, "FARMLAND", "L" + BLOCK + ";"));
        t.put("other/Effects", cls("other/Effects", "java/lang/Object", null, Opcodes.ACC_PUBLIC, "COMFORT", "L" + HOLDER + ";"));
        try (TargetClasspath target = TargetClasspath.builder().addSource(ClassSource.memory("t", t), TargetClasspath.Role.MINECRAFT).build()) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            MethodNode narrow = read(FieldTypeFixer.fix(Map.of("addon/Reader", reader("other/Blocks", "FARMLAND")), target, counts));
            assertEquals("L" + BLOCK + ";", ((FieldInsnNode) first(narrow)).desc);
            MethodNode wide = read(FieldTypeFixer.fix(Map.of("addon/Reader", reader("other/Effects", "COMFORT")), target, counts));
            assertEquals("L" + HOLDER + ";", ((FieldInsnNode) first(wide)).desc);
            assertEquals(DEFERRED, ((TypeInsnNode) first(wide).getNext()).desc);
            assertEquals(2, counts.values().stream().mapToInt(Integer::intValue).sum());
        }
    }

    private static MethodNode read(Map<String, byte[]> classes) {
        ClassNode c = new ClassNode();
        new ClassReader(classes.get("addon/Reader")).accept(c, 0);
        return c.methods.stream().filter(m -> m.name.equals("read")).findFirst().orElseThrow();
    }

    private static AbstractInsnNode first(MethodNode m) {
        for (AbstractInsnNode i : m.instructions) {
            if (i.getOpcode() >= 0) {
                return i;
            }
        }
        throw new AssertionError();
    }
}
