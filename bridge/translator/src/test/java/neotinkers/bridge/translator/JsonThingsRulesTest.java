package neotinkers.bridge.translator;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import neotinkers.bridge.translator.data.JsonThingsRules;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** JSON Things 1.20.1 definitions read by JSON Things 1.21.1 */
class JsonThingsRulesTest {
    private static JsonObject run(String json) {
        return JsonParser.parseString(new String(JsonThingsRules.translate(json.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void toolIconNbtGoesToCustomData() {
        JsonObject tab = run("""
            {"icon": {"item": "tinkers_katanas:katana", "nbt": {"tic_display": true, "tic_materials": ["tconstruct:ui_render#head"]}},
             "items": ["tinkers_katanas:katana"]}""");
        JsonObject icon = tab.getAsJsonObject("icon");
        assertFalse(icon.has("nbt"));
        JsonObject tool = icon.getAsJsonObject("components").getAsJsonObject("minecraft:custom_data");
        assertTrue(tool.get("tic_display").getAsBoolean());
        assertEquals("tconstruct:ui_render#head", tool.getAsJsonArray("tic_materials").get(0).getAsString());
    }

    @Test
    void snbtStringAndVanillaKeys() {
        JsonObject stack = run("""
            {"item": "minecraft:diamond_sword", "nbt": "{Damage:5,display:{Name:'{\\"text\\":\\"Blade\\"}'},Enchantments:[{id:\\"minecraft:sharpness\\",lvl:2s}],Custom:1b}"}""");
        JsonObject c = stack.getAsJsonObject("components");
        assertEquals(5, c.get("minecraft:damage").getAsInt());
        assertEquals("Blade", c.getAsJsonObject("minecraft:custom_name").get("text").getAsString());
        assertEquals(2, c.getAsJsonObject("minecraft:enchantments").getAsJsonObject("levels").get("minecraft:sharpness").getAsInt());
        assertTrue(c.getAsJsonObject("minecraft:custom_data").has("Custom"));
    }

    @Test
    void definitionsWithoutStacksAreUnchanged() {
        String item = "{\"type\": \"tconstruct:tool\", \"max_stack_size\": 1}";
        assertEquals(item, new String(JsonThingsRules.translate(item.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8));
    }

    @Test
    void itemListedByItsTabDropsTheGroup() {
        java.util.Map<String, byte[]> in = new java.util.LinkedHashMap<>();
        in.put("things/kat/creative_mode_tab/kat.json", "{\"icon\": \"kat:katana\", \"items\": [\"kat:katana\"]}".getBytes(StandardCharsets.UTF_8));
        in.put("things/kat/item/katana.json", "{\"type\": \"tconstruct:tool\", \"group\": \"kat:kat\"}".getBytes(StandardCharsets.UTF_8));
        in.put("things/kat/item/other.json", "{\"type\": \"tconstruct:tool\", \"group\": \"kat:kat\"}".getBytes(StandardCharsets.UTF_8));
        in.put("things/kat/block/ore.json", "{\"type\": \"plain\", \"item\": {\"group\": \"kat:kat\"}}".getBytes(StandardCharsets.UTF_8));
        in.put("things/kat/creative_mode_tab/kat.json", "{\"icon\": \"kat:katana\", \"items\": [\"kat:katana\", \"kat:ore\"]}".getBytes(StandardCharsets.UTF_8));
        java.util.Map<String, byte[]> out = JsonThingsRules.translateAll(in);
        assertFalse(JsonParser.parseString(new String(out.get("things/kat/item/katana.json"), StandardCharsets.UTF_8)).getAsJsonObject().has("group"));
        assertTrue(JsonParser.parseString(new String(out.get("things/kat/item/other.json"), StandardCharsets.UTF_8)).getAsJsonObject().has("group"));
        assertFalse(JsonParser.parseString(new String(out.get("things/kat/block/ore.json"), StandardCharsets.UTF_8)).getAsJsonObject()
            .getAsJsonObject("item").has("group"), "block items listed by the tab drop the group too");
    }
}
