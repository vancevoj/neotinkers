package neotinkers.bridge.translator.legacy;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Class hierarchy in final (1.21.1 / NeoForge) names, built from the addon's own classes plus the target classpath.
 * Used to match rules against subclasses ({@code ServerPlayer.hasEffect} hits a {@code LivingEntity} rule) and to
 * compute stack map frames without loading any class.
 */
public final class Hierarchy {
    /** Minimal view of a class: final super name, final interface names, interface flag. */
    public record Node(String superName, List<String> interfaces, boolean isInterface) {
    }

    private final Map<String, Node> addon = new HashMap<>();
    private final Function<String, Node> target;
    private final Map<String, Set<String>> supertypes = new HashMap<>();

    /**
     * @param addonClasses addon classes keyed by their old internal name (super names still old)
     * @param rules        for old to final type names
     * @param target       final name to node for the target classpath, or null when unknown
     */
    public Hierarchy(Map<String, ClassNode> addonClasses, LegacyRules rules, Function<String, Node> target) {
        for (ClassNode c : addonClasses.values()) {
            addon.put(rules.mapType(c.name), new Node(c.superName == null ? null : rules.mapType(c.superName),
                    c.interfaces.stream().map(rules::mapType).toList(), (c.access & Opcodes.ACC_INTERFACE) != 0));
        }
        this.target = target;
    }

    public Node node(String finalName) {
        Node n = addon.get(finalName);
        return n != null ? n : target.apply(finalName);
    }

    /** All supertypes of a class (final names), including itself. Unknown classes contribute only themselves. */
    public Set<String> supertypes(String finalName) {
        Set<String> cached = supertypes.get(finalName);
        if (cached != null) {
            return cached;
        }
        Set<String> out = new LinkedHashSet<>();
        Deque<String> todo = new ArrayDeque<>();
        todo.add(finalName);
        while (!todo.isEmpty()) {
            String c = todo.poll();
            if (!out.add(c)) {
                continue;
            }
            Node n = node(c);
            if (n != null) {
                if (n.superName() != null) {
                    todo.add(n.superName());
                }
                todo.addAll(n.interfaces());
            }
        }
        Set<String> result = Collections.unmodifiableSet(out);
        supertypes.put(finalName, result);
        return result;
    }

    public boolean isSubtype(String finalName, String finalSuper) {
        return finalName.equals(finalSuper) || supertypes(finalName).contains(finalSuper);
    }

    /** Common superclass for frame computation; falls back to Object when either side is unknown or an interface. */
    public String commonSuperClass(String a, String b) {
        if (isSubtype(a, b)) {
            return b;
        }
        if (isSubtype(b, a)) {
            return a;
        }
        Node na = node(a), nb = node(b);
        if (na == null || nb == null || na.isInterface() || nb.isInterface()) {
            return "java/lang/Object";
        }
        String c = a;
        while (c != null) {
            if (isSubtype(b, c)) {
                return c;
            }
            Node n = node(c);
            c = n == null ? null : n.superName();
        }
        return "java/lang/Object";
    }
}
