package neotinkers.bridge.translator.jar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import neotinkers.bridge.translator.util.Json;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A mixin config JSON file. Missing or unparseable configs are represented with {@link #present()} false. */
public final class MixinConfig {
    /** Where a mixin class is listed. */
    public enum Side { COMMON, CLIENT, SERVER }

    /** A listed mixin class as an internal name. */
    public record Entry(String className, Side side) {
    }

    private final String name;
    private final JsonObject raw;
    private final List<Entry> entries = new ArrayList<>();

    MixinConfig(String name, JsonObject raw) {
        this.name = name;
        this.raw = raw;
        if (raw != null) {
            String pkg = Json.str(raw, "package");
            String prefix = pkg == null || pkg.isEmpty() ? "" : pkg.replace('.', '/') + "/";
            add(raw, "mixins", prefix, Side.COMMON);
            add(raw, "client", prefix, Side.CLIENT);
            add(raw, "server", prefix, Side.SERVER);
        }
    }

    private void add(JsonObject o, String key, String prefix, Side side) {
        JsonArray a = Json.array(o, key);
        if (a == null) {
            return;
        }
        for (JsonElement e : a) {
            if (Json.isString(e)) {
                entries.add(new Entry(prefix + e.getAsString().replace('.', '/'), side));
            }
        }
    }

    public String name() {
        return name;
    }

    public boolean present() {
        return raw != null;
    }

    public JsonObject raw() {
        return raw;
    }

    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    public String refmap() {
        return Json.str(raw, "refmap");
    }

    public String plugin() {
        return Json.str(raw, "plugin");
    }

    public boolean required() {
        return raw != null && raw.has("required") && raw.get("required").isJsonPrimitive() && raw.get("required").getAsBoolean();
    }

    /** {@code injectors.defaultRequire}, 0 when absent (Mixin's own default). */
    public int defaultRequire() {
        JsonObject inj = Json.obj(raw, "injectors");
        if (inj != null && inj.has("defaultRequire") && inj.get("defaultRequire").isJsonPrimitive()) {
            try {
                return inj.get("defaultRequire").getAsInt();
            } catch (RuntimeException e) {
                return 0;
            }
        }
        return 0;
    }
}
