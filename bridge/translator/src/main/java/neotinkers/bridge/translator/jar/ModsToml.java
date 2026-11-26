package neotinkers.bridge.translator.jar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Parsed Forge 1.20.1 {@code META-INF/mods.toml}. Raw maps are kept so nothing is lost on translation. */
public final class ModsToml {
    private final Map<String, Object> raw;
    private final List<ModInfo> mods = new ArrayList<>();
    private final List<Dependency> dependencies = new ArrayList<>();
    private final List<String> mixinConfigs = new ArrayList<>();

    ModsToml(Map<String, Object> raw) {
        this.raw = raw;
        for (Map<String, Object> m : tables(raw.get("mods"))) {
            mods.add(new ModInfo(m));
        }
        if (raw.get("dependencies") instanceof Map<?, ?> deps) {
            for (Map.Entry<?, ?> e : deps.entrySet()) {
                for (Map<String, Object> d : tables(e.getValue())) {
                    dependencies.add(new Dependency(String.valueOf(e.getKey()), d));
                }
            }
        }
        for (Map<String, Object> m : tables(raw.get("mixins"))) {
            if (m.get("config") instanceof String s) {
                mixinConfigs.add(s);
            }
        }
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> tables(Object o) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (o instanceof List<?> l) {
            for (Object x : l) {
                if (x instanceof Map<?, ?>) {
                    out.add((Map<String, Object>) x);
                }
            }
        } else if (o instanceof Map<?, ?>) {
            out.add((Map<String, Object>) o);
        }
        return out;
    }

    public Map<String, Object> raw() {
        return Collections.unmodifiableMap(raw);
    }

    public String string(String key) {
        return raw.get(key) instanceof String s ? s : null;
    }

    public String modLoader() {
        return string("modLoader");
    }

    public String loaderVersion() {
        return string("loaderVersion");
    }

    public List<ModInfo> mods() {
        return Collections.unmodifiableList(mods);
    }

    public List<Dependency> dependencies() {
        return Collections.unmodifiableList(dependencies);
    }

    /** {@code [[mixins]]} entries (NeoForge style; rare in Forge 1.20.1 jars). */
    public List<String> mixinConfigs() {
        return Collections.unmodifiableList(mixinConfigs);
    }

    public List<String> modIds() {
        List<String> out = new ArrayList<>();
        for (ModInfo m : mods) {
            if (m.modId() != null) {
                out.add(m.modId());
            }
        }
        return out;
    }

    /** One {@code [[mods]]} entry. */
    public record ModInfo(Map<String, Object> raw) {
        public String get(String key) {
            Object v = raw.get(key);
            return v == null ? null : String.valueOf(v);
        }

        public String modId() {
            return get("modId");
        }

        public String version() {
            return get("version");
        }

        public String displayName() {
            return get("displayName");
        }
    }

    /** One {@code [[dependencies.<of>]]} entry. */
    public record Dependency(String of, Map<String, Object> raw) {
        public Dependency {
            raw = new LinkedHashMap<>(raw);
        }

        public String modId() {
            return raw.get("modId") instanceof String s ? s : null;
        }

        /** Forge 1.20.1 {@code mandatory}, null when absent. */
        public Boolean mandatory() {
            return raw.get("mandatory") instanceof Boolean b ? b : null;
        }

        /** Newer {@code type} key (required, optional, incompatible, discouraged), null when absent. */
        public String type() {
            return raw.get("type") instanceof String s ? s.toLowerCase(java.util.Locale.ROOT) : null;
        }

        public boolean required() {
            return Boolean.TRUE.equals(mandatory()) || "required".equals(type());
        }

        public String versionRange() {
            return raw.get("versionRange") instanceof String s ? s : null;
        }

        public String ordering() {
            return raw.get("ordering") instanceof String s ? s : null;
        }

        public String side() {
            return raw.get("side") instanceof String s ? s : null;
        }
    }
}
