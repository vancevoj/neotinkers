package neotinkers.bridge.translator.legacy;

import neotinkers.bridge.translator.verify.TargetClasspath;
import neotinkers.bridge.translator.verify.ClassInfo;
import neotinkers.bridge.translator.verify.ClassLookup;
import neotinkers.bridge.translator.verify.Resolver;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Field reads whose field still exists in another mod but with a related type. On 1.20.1 mods kept registry entries in
 * {@code RegistryObject} fields; their 1.21.1 versions use {@code DeferredBlock}, {@code DeferredItem} (subclasses of the
 * {@code DeferredHolder} the addon expects now) or plain {@code Holder} (a supertype). The JVM links fields by exact type,
 * so such a read failed with NoSuchFieldError although the value is what the addon wants. A narrower field type is used
 * as is; a wider one gets a cast back to the expected type (registry fields hold DeferredHolders in practice).
 */
final class FieldTypeFixer {
    private FieldTypeFixer() {
    }

    /** Returns the classes with fixed field reads (same map when nothing changed) and counts fixes in {@code counts}. */
    static Map<String, byte[]> fix(Map<String, byte[]> classes, TargetClasspath target, Map<String, Integer> counts) {
        Map<String, ClassInfo> own = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            own.put(e.getKey(), ClassInfo.read(e.getValue(), "addon"));
        }
        Resolver resolver = new Resolver(new ClassLookup(own, Map.of(), target));
        Map<String, byte[]> out = null;
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            ClassNode c = new ClassNode();
            new ClassReader(e.getValue()).accept(c, 0);
            boolean changed = false;
            for (MethodNode m : c.methods) {
                if (m.instructions == null) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn instanceof FieldInsnNode fi && (fi.getOpcode() == Opcodes.GETSTATIC || fi.getOpcode() == Opcodes.GETFIELD)
                            && !own.containsKey(fi.owner) && fi.desc.startsWith("L")) {
                        changed |= fixRead(m, fi, resolver, counts);
                    }
                }
            }
            if (changed) {
                ClassWriter cw = new ClassWriter(0);
                c.accept(cw);
                if (out == null) {
                    out = new LinkedHashMap<>(classes);
                }
                out.put(e.getKey(), cw.toByteArray());
            }
        }
        return out == null ? classes : out;
    }

    private static boolean fixRead(MethodNode m, FieldInsnNode fi, Resolver resolver, Map<String, Integer> counts) {
        Resolver.Resolution r = resolver.field(fi.owner, fi.name, fi.desc);
        if (r.status() != Resolver.Status.MISSING_MEMBER) {
            return false;
        }
        List<String> descs = resolver.descriptorsNamed(fi.owner, fi.name, false);
        if (descs.size() != 1 || !descs.get(0).startsWith("L")) {
            return false;
        }
        String expected = Type.getType(fi.desc).getInternalName();
        String actual = Type.getType(descs.get(0)).getInternalName();
        if (resolver.isSubtype(actual, expected)) {
            fi.desc = descs.get(0);
            counts.merge("field read with a narrower 1.21.1 type", 1, Integer::sum);
            return true;
        }
        if (resolver.isSubtype(expected, actual)) {
            fi.desc = descs.get(0);
            m.instructions.insert(fi, new TypeInsnNode(Opcodes.CHECKCAST, expected));
            counts.merge("field read with a wider 1.21.1 type, cast back", 1, Integer::sum);
            return true;
        }
        return false;
    }
}
