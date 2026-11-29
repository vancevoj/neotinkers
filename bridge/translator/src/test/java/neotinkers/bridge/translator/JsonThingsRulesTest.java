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
    void toolIconNbtBecomesToolDataComponent() {
        JsonObject tab = run("""
            {"icon": {"item": "tinkers_katanas:katana", "nbt": {"tic_display": true, "tic_materials": ["tconstruct:ui_render#head"]}},
             "items": ["tinkers_katanas:katana"]}""");
        JsonObject icon = tab.getAsJsonObject("icon");
        assertFalse(icon.has("nbt"));
        JsonObject tool = icon.getAsJsonObject("components").getAsJsonObject("tconstruct:tool_data");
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
}
