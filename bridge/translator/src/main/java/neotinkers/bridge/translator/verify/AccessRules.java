package neotinkers.bridge.translator.verify;

import neotinkers.bridge.translator.jar.AccessTransformer;
import neotinkers.bridge.translator.util.Names;
import neotinkers.bridge.translator.verify.ClassInfo.MemberInfo;
import org.objectweb.asm.Opcodes;

import java.util.HashMap;
import java.util.Map;

/**
 * JVM access checks for references from addon classes into target classes, with the addon's own (remapped)
 * access transformer applied on top of the target (which already includes NeoForge's ATs).
 */
public final class AccessRules {
    private static final int PRIVATE = 0, PACKAGE = 1, PROTECTED = 2, PUBLIC = 3;

    private final Map<String, Integer> classLevel = new HashMap<>();
    private final Map<String, Integer> memberLevel = new HashMap<>();
    private final Map<String, Boolean> definalized = new HashMap<>();

    public AccessRules(AccessTransformer at) {
        if (at == null) {
            return;
        }
        for (AccessTransformer.Entry e : at.entries()) {
            int lvl = switch (e.level()) {
                case "public" -> PUBLIC;
                case "protected" -> PROTECTED;
                case "default" -> PACKAGE;
                default -> PRIVATE;
            };
            String key;
            if (e.isClass()) {
                classLevel.merge(e.className(), lvl, Math::max);
                continue;
            } else if (e.isWildcard()) {
                key = e.className() + (e.isMethod() ? ".*()" : ".*");
            } else {
                key = e.className() + "." + e.member() + (e.isMethod() ? e.desc() : "");
            }
            memberLevel.merge(key, lvl, Math::max);
            if (e.access().endsWith("-f")) {
                definalized.put(key, true);
            }
        }
    }

    private static int level(int access) {
        if ((access & Opcodes.ACC_PUBLIC) != 0) {
            return PUBLIC;
        }
        if ((access & Opcodes.ACC_PROTECTED) != 0) {
            return PROTECTED;
        }
        if ((access & Opcodes.ACC_PRIVATE) != 0) {
            return PRIVATE;
        }
        return PACKAGE;
    }

    private int effective(ClassInfo declaring, MemberInfo m, boolean method) {
        int lvl = level(m.access());
        String base = declaring.name() + ".";
        Integer at = memberLevel.get(base + m.name() + (method ? m.desc() : ""));
        if (at != null) {
            lvl = Math.max(lvl, at);
        }
        Integer wild = memberLevel.get(base + (method ? "*()" : "*"));
        if (wild != null) {
            lvl = Math.max(lvl, wild);
        }
        return lvl;
    }

    /** True when the addon's AT removes {@code final} from this member. */
    public boolean definalized(ClassInfo declaring, MemberInfo m, boolean method) {
        String base = declaring.name() + ".";
        return definalized.containsKey(base + m.name() + (method ? m.desc() : "")) || definalized.containsKey(base + (method ? "*()" : "*"));
    }

    /** Class accessibility (public, AT widened, or same package). */
    public boolean classAccessible(ClassInfo c, String from) {
        if (c.isPublic() || classLevel.getOrDefault(c.name(), PRIVATE) == PUBLIC) {
            return true;
        }
        return Names.packageOf(c.name()).equals(Names.packageOf(from));
    }

    /**
     * Member accessibility from class {@code from} (JVMS 5.4.4 plus the protected receiver rule of 4.10.1.8:
     * an instance protected member of another package may only be used on {@code from} or its subclasses, which is
     * why {@code otherBlock.onRemove(...)} breaks where {@code super.onRemove(...)} still works).
     *
     * @param opcode   the instruction (GETFIELD, INVOKEVIRTUAL, INVOKESPECIAL, ...)
     * @param refOwner the class named by the instruction, i.e. the static type of the receiver
     */
    public boolean memberAccessible(ClassInfo declaring, MemberInfo m, boolean method, String from, Resolver resolver,
                                    int opcode, String refOwner) {
        int lvl = effective(declaring, m, method);
        boolean samePackage = Names.packageOf(declaring.name()).equals(Names.packageOf(from));
        return switch (lvl) {
            case PUBLIC -> true;
            case PROTECTED -> {
                if (samePackage) {
                    yield true;
                }
                if (!resolver.isSubtype(from, declaring.name())) {
                    yield false;
                }
                boolean receiverCheck = !m.isStatic() && !m.name().equals("<init>") && (opcode == Opcodes.INVOKEVIRTUAL
                        || opcode == Opcodes.INVOKEINTERFACE || opcode == Opcodes.GETFIELD || opcode == Opcodes.PUTFIELD);
                yield !receiverCheck || resolver.isSubtype(refOwner, from);
            }
            case PACKAGE -> samePackage;
            default -> declaring.name().equals(from);
        };
    }
}
