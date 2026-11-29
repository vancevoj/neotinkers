package neotinkers.bridge.translator.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import neotinkers.bridge.translator.util.Json;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * JSON Things definitions ({@code things/} in an addon jar) from JSON Things 1.20.1 (0.9) for JSON Things 1.21.1 (0.13).
 * <p>
 * The file formats are the same apart from item stacks: 1.20.1 gave a stack its item NBT under {@code nbt} (an object or an SNBT string),
 * 1.21.1 reads data components under {@code components}. The vanilla keys a stack definition uses move to their components
 * and anything else, Tinkers tool data included, goes to
 * {@code minecraft:custom_data}. JSON Things reads stacks before mods register their own data components, so tool data
 * cannot go to {@code tconstruct:tool_data} here; Neo Tinkers' reads tool data in the 1.20.1 format from custom data.
 * The Tinkers item types ({@code tconstruct:tool}, {@code tconstruct:tool_part}, {@code tconstruct:part_cast}...) are provided by
 * Neo Tinkers' itself when JSON Things for 1.21.1 is installed.
 */
public final class JsonThingsRules {
    private JsonThingsRules() {}

    /** Checks if the jar entry is a JSON Things definition */
    public static boolean isThing(String path) {
        return path.startsWith("things/") && path.endsWith(".json");
    }

    /**
     * Translates all JSON Things definitions of one addon. Besides the stack rewrite: an item whose {@code group} is a creative tab of the
     * addon that also lists it in {@code items} would be added twice. Forge 1.20.1 merged that silently, NeoForge refuses duplicates, so
     * the item keeps only the tab's entry (same tab contents and order as on Forge).
     * @param things  Jar path to bytes, every entry a JSON Things definition
     * @return  Translated entries, same keys
     */
    public static Map<String, byte[]> translateAll(Map<String, byte[]> things) {
        Map<String, JsonElement> parsed = new java.util.LinkedHashMap<>();
        java.util.Set<String> changed = new java.util.HashSet<>();
        Map<String, java.util.Set<String>> tabItems = new java.util.HashMap<>();
        for (Map.Entry<String, byte[]> e : things.entrySet()) {
            JsonElement json = Json.parseLenient(e.getValue()).orElse(null);
            if (json == null) {
                continue;
            }
            parsed.put(e.getKey(), json);
            if (rewrite(json)) {
                changed.add(e.getKey());
            }
            String tab = thingId(e.getKey(), "creative_mode_tab");
            if (tab != null && json.isJsonObject() && json.getAsJsonObject().has("items") && json.getAsJsonObject().get("items").isJsonArray()) {
                java.util.Set<String> ids = tabItems.computeIfAbsent(tab, k -> new java.util.HashSet<>());
                for (JsonElement entry : json.getAsJsonObject().getAsJsonArray("items")) {
                    if (entry.isJsonPrimitive()) {
                        ids.add(withNamespace(entry.getAsString()));
                    } else if (entry.isJsonObject() && entry.getAsJsonObject().has("item")) {
                        ids.add(withNamespace(entry.getAsJsonObject().get("item").getAsString()));
                    }
                }
            }
        }
        for (Map.Entry<String, JsonElement> e : parsed.entrySet()) {
            if (!e.getValue().isJsonObject()) {
                continue;
            }
            // items, and the items of blocks (their "item" object; the block item has the block's id)
            String item = thingId(e.getKey(), "item");
            JsonObject obj = e.getValue().getAsJsonObject();
            if (item == null) {
                item = thingId(e.getKey(), "block");
                obj = item != null && obj.has("item") && obj.get("item").isJsonObject() ? obj.getAsJsonObject("item") : null;
            }
            if (item != null && obj != null && obj.has("group") && obj.get("group").isJsonPrimitive()
                && tabItems.getOrDefault(withNamespace(obj.get("group").getAsString()), java.util.Set.of()).contains(item)) {
                obj.remove("group");
                changed.add(e.getKey());
            }
        }
        Map<String, byte[]> out = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, byte[]> e : things.entrySet()) {
            out.put(e.getKey(), changed.contains(e.getKey()) ? Json.pretty(parsed.get(e.getKey())).getBytes(StandardCharsets.UTF_8) : e.getValue());
        }
        return out;
    }

    /** Id of a thing from its path, {@code things/<ns>/<kind>/<path>.json}, or null if it is another kind */
    static String thingId(String path, String kind) {
        String[] parts = path.split("/", 4);
        if (parts.length < 4 || !parts[2].equals(kind)) {
            return null;
        }
        return parts[1] + ":" + parts[3].substring(0, parts[3].length() - ".json".length());
    }

    private static String withNamespace(String id) {
        return id.contains(":") ? id : "minecraft:" + id;
    }

    /** Translates one definition, returns the bytes unchanged if nothing needed changing or the file is not valid JSON */
    public static byte[] translate(byte[] bytes) {
        JsonElement parsed = Json.parseLenient(bytes).orElse(null);
        if (parsed == null || !rewrite(parsed)) {
            return bytes;
        }
        return Json.pretty(parsed).getBytes(StandardCharsets.UTF_8);
    }

    /** Rewrites every stack definition in the element, returns true if anything changed */
    static boolean rewrite(JsonElement element) {
        boolean changed = false;
        if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            if (obj.has("nbt") && !obj.has("components")) {
                JsonObject components = components(obj.remove("nbt"));
                if (!components.isEmpty()) {
                    obj.add("components", components);
                }
                changed = true;
            }
            for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                changed |= rewrite(e.getValue());
            }
        } else if (element.isJsonArray()) {
            for (JsonElement e : element.getAsJsonArray()) {
                changed |= rewrite(e);
            }
        }
        return changed;
    }

    /** Converts 1.20.1 item NBT (object or SNBT string) to 1.21.1 data components */
    static JsonObject components(JsonElement nbt) {
        JsonObject tag;
        if (nbt.isJsonPrimitive() && nbt.getAsJsonPrimitive().isString()) {
            JsonElement parsed = Snbt.parse(nbt.getAsString());
            tag = parsed != null && parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject();
        } else if (nbt.isJsonObject()) {
            tag = nbt.getAsJsonObject().deepCopy();
        } else {
            tag = new JsonObject();
        }
        JsonObject components = new JsonObject();
        JsonObject custom = new JsonObject();
        for (Map.Entry<String, JsonElement> e : tag.entrySet()) {
            String key = e.getKey();
            JsonElement value = e.getValue();
            if (key.equals("Damage") && value.isJsonPrimitive() && !tagHasTool(tag)) {
                components.add("minecraft:damage", value);
            } else if (key.equals("Unbreakable")) {
                if (isTrue(value)) {
                    components.add("minecraft:unbreakable", new JsonObject());
                }
            } else if (key.equals("display") && value.isJsonObject() && value.getAsJsonObject().has("Name")) {
                JsonElement name = value.getAsJsonObject().get("Name");
                components.add("minecraft:custom_name", name.isJsonPrimitive() ? Json.parseLenient(name.getAsString().getBytes(StandardCharsets.UTF_8)).orElse(name) : name);
            } else if (key.equals("Enchantments") && value.isJsonArray()) {
                JsonObject levels = new JsonObject();
                for (JsonElement ench : value.getAsJsonArray()) {
                    if (ench.isJsonObject() && ench.getAsJsonObject().has("id")) {
                        JsonObject en = ench.getAsJsonObject();
                        levels.add(en.get("id").getAsString(), new JsonPrimitive(en.has("lvl") ? en.get("lvl").getAsInt() : 1));
                    }
                }
                JsonObject enchantments = new JsonObject();
                enchantments.add("levels", levels);
                components.add("minecraft:enchantments", enchantments);
            } else {
                custom.add(key, value);
            }
        }
        if (!custom.isEmpty()) {
            components.add("minecraft:custom_data", custom);
        }
        return components;
    }

    /** Tinkers tools keep their damage in the tool data */
    private static boolean tagHasTool(JsonObject tag) {
        return tag.keySet().stream().anyMatch(k -> k.startsWith("tic_"));
    }

    /** NBT booleans are bytes, SNBT may also give true */
    private static boolean isTrue(JsonElement value) {
        if (!value.isJsonPrimitive()) {
            return false;
        }
        JsonPrimitive p = value.getAsJsonPrimitive();
        return p.isBoolean() ? p.getAsBoolean() : p.isNumber() && p.getAsInt() != 0;
    }
}
