package neotinkers.bridge.translator.verify;

import neotinkers.bridge.translator.verify.ClassInfo.MemberInfo;
import org.objectweb.asm.Opcodes;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** JVM style member resolution (JVMS 5.4.3) over a {@link ClassLookup}, walking supers and interfaces across jars. */
public final class Resolver {
    public enum Status { FOUND, MISSING_CLASS, MISSING_MEMBER, UNKNOWN_HIERARCHY, INCOMPATIBLE_KIND }

    /**
     * @param member       resolved member when FOUND
     * @param declaring    class declaring it
     * @param missingClass the owner (MISSING_CLASS) or the first unknown supertype (UNKNOWN_HIERARCHY)
     */
    public record Resolution(Status status, MemberInfo member, ClassInfo declaring, String missingClass, boolean missingInSuperChain) {
        static Resolution found(ClassInfo c, MemberInfo m) {
            return new Resolution(Status.FOUND, m, c, null, false);
        }

        static Resolution of(Status s, String missing) {
            return new Resolution(s, null, null, missing, false);
        }

        static Resolution unknown(String missing, boolean inSuperChain) {
            return new Resolution(Status.UNKNOWN_HIERARCHY, null, null, missing, inSuperChain);
        }

        public boolean found() {
            return status == Status.FOUND;
        }
    }

    private final ClassLookup lookup;

    public Resolver(ClassLookup lookup) {
        this.lookup = lookup;
    }

    public ClassLookup lookup() {
        return lookup;
    }

    /** Resolves a method reference; {@code itf} is true for InterfaceMethodref. */
    public Resolution method(String owner, String name, String desc, boolean itf) {
        String o = owner.startsWith("[") ? "java/lang/Object" : owner;
        ClassInfo c = lookup.find(o);
        if (c == null) {
            return Resolution.of(Status.MISSING_CLASS, o);
        }
        if (!owner.startsWith("[") && itf != c.isInterface()) {
            return Resolution.of(Status.INCOMPATIBLE_KIND, o);
        }
        String missing = null;
        boolean missingInChain = false;
        List<ClassInfo> chain = new ArrayList<>();
        if (!c.isInterface()) {
            ClassInfo cur = c;
            while (cur != null) {
                MemberInfo m = cur.method(name, desc);
                if (m != null) {
                    return Resolution.found(cur, m);
                }
                MemberInfo poly = signaturePolymorphic(cur, name);
                if (poly != null) {
                    return Resolution.found(cur, poly);
                }
                chain.add(cur);
                String sup = cur.superName();
                if (sup == null) {
                    break;
                }
                ClassInfo next = lookup.find(sup);
                if (next == null) {
                    missing = sup;
                    missingInChain = true;
                    break;
                }
                cur = next;
            }
        } else {
            MemberInfo m = c.method(name, desc);
            if (m != null) {
                return Resolution.found(c, m);
            }
            chain.add(c);
            ClassInfo obj = lookup.find("java/lang/Object");
            if (obj != null) {
                MemberInfo om = obj.method(name, desc);
                if (om != null && (om.access() & Opcodes.ACC_PUBLIC) != 0 && !om.isStatic()) {
                    return Resolution.found(obj, om);
                }
            }
        }
        Deque<String> q = new ArrayDeque<>();
        for (ClassInfo x : chain) {
            q.addAll(x.interfaces());
        }
        Set<String> seen = new HashSet<>();
        while (!q.isEmpty()) {
            String in = q.poll();
            if (!seen.add(in)) {
                continue;
            }
            ClassInfo i = lookup.find(in);
            if (i == null) {
                if (missing == null) {
                    missing = in;
                }
                continue;
            }
            MemberInfo m = i.method(name, desc);
            if (m != null && !m.isPrivate() && (!m.isStatic() || in.equals(o))) {
                return Resolution.found(i, m);
            }
            q.addAll(i.interfaces());
        }
        return missing != null ? Resolution.unknown(missing, missingInChain) : Resolution.of(Status.MISSING_MEMBER, null);
    }

    private static MemberInfo signaturePolymorphic(ClassInfo c, String name) {
        if (!c.name().equals("java/lang/invoke/MethodHandle") && !c.name().equals("java/lang/invoke/VarHandle")) {
            return null;
        }
        for (MemberInfo m : c.methods()) {
            if (m.name().equals(name) && (m.access() & (Opcodes.ACC_NATIVE | Opcodes.ACC_VARARGS)) == (Opcodes.ACC_NATIVE | Opcodes.ACC_VARARGS)) {
                return m;
            }
        }
        return null;
    }

    /** Resolves a field reference: declared, then superinterfaces, then superclass (recursively). */
    public Resolution field(String owner, String name, String desc) {
        ClassInfo c = lookup.find(owner);
        if (c == null) {
            return Resolution.of(Status.MISSING_CLASS, owner);
        }
        String[] missing = new String[2];
        Resolution r = fieldIn(c, name, desc, new HashSet<>(), missing);
        if (r != null) {
            return r;
        }
        return missing[0] != null ? Resolution.unknown(missing[0], missing[1] != null) : Resolution.of(Status.MISSING_MEMBER, null);
    }

    private Resolution fieldIn(ClassInfo c, String name, String desc, Set<String> seen, String[] missing) {
        if (!seen.add(c.name())) {
            return null;
        }
        MemberInfo f = c.field(name, desc);
        if (f != null) {
            return Resolution.found(c, f);
        }
        for (String in : c.interfaces()) {
            ClassInfo i = lookup.find(in);
            if (i == null) {
                if (missing[0] == null) {
                    missing[0] = in;
                }
                continue;
            }
            Resolution r = fieldIn(i, name, desc, seen, missing);
            if (r != null) {
                return r;
            }
        }
        if (c.superName() != null) {
            ClassInfo s = lookup.find(c.superName());
            if (s == null) {
                if (missing[0] == null) {
                    missing[0] = c.superName();
                }
                missing[1] = c.superName();
                return null;
            }
            return fieldIn(s, name, desc, seen, missing);
        }
        return null;
    }

    /**
     * The first class in {@code owner}'s hierarchy (breadth first, super before interfaces) that is not shipped by
     * the addon: the class a failing reference "really" points at. Null when the whole hierarchy is the addon's.
     */
    public String firstExternal(String owner) {
        if (!lookup.isAddon(owner)) {
            return owner;
        }
        Deque<String> q = new ArrayDeque<>();
        q.add(owner);
        Set<String> seen = new HashSet<>();
        while (!q.isEmpty()) {
            String c = q.poll();
            if (!seen.add(c)) {
                continue;
            }
            if (!lookup.isAddon(c)) {
                return c;
            }
            ClassInfo ci = lookup.find(c);
            if (ci.superName() != null) {
                q.add(ci.superName());
            }
            q.addAll(ci.interfaces());
        }
        return null;
    }

    /** The first non-addon class on the superclass chain of {@code owner} (interfaces ignored), or null. */
    public String firstExternalSuper(String owner) {
        String c = owner;
        Set<String> seen = new HashSet<>();
        while (c != null && seen.add(c)) {
            if (!lookup.isAddon(c)) {
                return c;
            }
            ClassInfo ci = lookup.find(c);
            c = ci == null ? null : ci.superName();
        }
        return null;
    }

    /** True when {@code sub} equals or extends/implements {@code sup}. */
    public boolean isSubtype(String sub, String sup) {
        Deque<String> q = new ArrayDeque<>();
        q.add(sub);
        Set<String> seen = new HashSet<>();
        while (!q.isEmpty()) {
            String c = q.poll();
            if (!seen.add(c)) {
                continue;
            }
            if (c.equals(sup)) {
                return true;
            }
            ClassInfo ci = lookup.find(c);
            if (ci == null) {
                continue;
            }
            if (ci.superName() != null) {
                q.add(ci.superName());
            }
            q.addAll(ci.interfaces());
        }
        return false;
    }

    /** Every supertype (breadth first, including the class), stopping at unknown classes. */
    public Set<String> supertypes(String name) {
        Set<String> out = new LinkedHashSet<>();
        Deque<String> q = new ArrayDeque<>();
        q.add(name);
        while (!q.isEmpty()) {
            String c = q.poll();
            if (!out.add(c)) {
                continue;
            }
            ClassInfo ci = lookup.find(c);
            if (ci == null) {
                continue;
            }
            if (ci.superName() != null) {
                q.add(ci.superName());
            }
            q.addAll(ci.interfaces());
        }
        return out;
    }

    /** Descriptors of members with this name anywhere in the hierarchy (for "only the signature changed"). */
    public List<String> descriptorsNamed(String owner, String name, boolean method) {
        List<String> out = new ArrayList<>();
        for (String c : supertypes(owner)) {
            ClassInfo ci = lookup.find(c);
            if (ci == null) {
                continue;
            }
            for (MemberInfo m : method ? ci.methods() : ci.fields()) {
                if (m.name().equals(name) && !out.contains(m.desc())) {
                    out.add(m.desc());
                }
            }
        }
        return out;
    }
}
