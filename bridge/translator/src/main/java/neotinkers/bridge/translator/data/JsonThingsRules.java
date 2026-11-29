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
 * 1.21.1 reads data components under {@code components}. Tinkers tool data moves to {@code tconstruct:tool_data}, the vanilla
 * keys a stack definition uses move to their components and anything else goes to {@code minecraft:custom_data}.
 * The Tinkers item types ({@code tconstruct:tool}, {@code tconstruct:tool_part}, {@code tconstruct:part_cast}...) are provided by
 * Neo Tinkers' itself when JSON Things for 1.21.1 is installed.
 */
public final class JsonThingsRules {
    private JsonThingsRules() {}

    /** Checks if the jar entry is a JSON Things definition */
    public static boolean isThing(String path) {
        return path.startsWith("things/") && path.endsWith(".json");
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
        JsonObject tool = new JsonObject();
        JsonObject custom = new JsonObject();
        for (Map.Entry<String, JsonElement> e : tag.entrySet()) {
            String key = e.getKey();
            JsonElement value = e.getValue();
            if (key.startsWith("tic_")) {
                tool.add(key, value);
            } else if (key.equals("Damage") && value.isJsonPrimitive()) {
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
        if (!tool.isEmpty()) {
            components.add("tconstruct:tool_data", tool);
        }
        if (!custom.isEmpty()) {
            components.add("minecraft:custom_data", custom);
        }
        return components;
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
