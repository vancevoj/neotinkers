package neotinkers.bridge.translator.verify;

import java.util.Map;

/** Layered class lookup for one addon: its own classes, its jar-in-jar classes, then the target classpath. */
public final class ClassLookup {
    /** Where a class was found. */
    public enum Origin { OWN, NESTED, TARGET, MISSING }

    private final Map<String, ClassInfo> own;
    private final Map<String, ClassInfo> nested;
    private final TargetClasspath target;

    public ClassLookup(Map<String, ClassInfo> own, Map<String, ClassInfo> nested, TargetClasspath target) {
        this.own = Map.copyOf(own);
        this.nested = Map.copyOf(nested);
        this.target = target;
    }

    public ClassInfo find(String name) {
        if (name == null) {
            return null;
        }
        ClassInfo c = own.get(name);
        if (c != null) {
            return c;
        }
        c = nested.get(name);
        return c != null ? c : target.get(name);
    }

    public Origin origin(String name) {
        if (own.containsKey(name)) {
            return Origin.OWN;
        }
        if (nested.containsKey(name)) {
            return Origin.NESTED;
        }
        return target.contains(name) ? Origin.TARGET : Origin.MISSING;
    }

    /** True for classes shipped by the addon (directly or as jar-in-jar). */
    public boolean isAddon(String name) {
        return own.containsKey(name) || nested.containsKey(name);
    }

    public boolean isOwn(String name) {
        return own.containsKey(name);
    }

    public Map<String, ClassInfo> own() {
        return own;
    }

    public TargetClasspath target() {
        return target;
    }
}
