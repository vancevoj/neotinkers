package neotinkers.bridge.translator;

import com.google.gson.JsonObject;
import neotinkers.bridge.translator.data.DataTranslator;
import neotinkers.bridge.translator.data.ForgeTags;
import neotinkers.bridge.translator.util.Json;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataTranslatorTest {
    private static DataTranslator.Result run(String... pathAndJson) {
        Map<String, byte[]> in = new LinkedHashMap<>();
        for (int i = 0; i < pathAndJson.length; i += 2) {
            in.put(pathAndJson[i], TestJars.utf8(pathAndJson[i + 1]));
        }
        return new DataTranslator().translate(in);
    }

    private static JsonObject json(DataTranslator.Result r, String path) {
        byte[] b = r.files().get(path);
        assertNotNull(b, "missing output " + path + " in " + r.files().keySet());
        return Json.parseObject(b).orElseThrow();
    }

    @Test
    void foldersAndForgeTagFiles() {
        assertEquals("data/x/recipe/a.json", DataTranslator.mapDataPath("data/x/recipes/a.json"));
        assertEquals("data/x/tags/item/a.json", DataTranslator.mapDataPath("data/x/tags/items/a.json"));
        assertEquals("data/x/loot_table/blocks/a.json", DataTranslator.mapDataPath("data/x/loot_tables/blocks/a.json"));
        assertEquals("data/c/tags/item/ingots/tin.json", DataTranslator.mapDataPath("data/forge/tags/items/ingots/tin.json"));
        assertEquals("data/c/tags/block/cobblestones.json", DataTranslator.mapDataPath("data/forge/tags/blocks/cobblestone.json"));
        assertEquals("data/x/neoforge/biome_modifier/ore.json", DataTranslator.mapDataPath("data/x/forge/biome_modifier/ore.json"));
        assertEquals("data/neoforge/loot_modifiers/global_loot_modifiers.json", DataTranslator.mapDataPath("data/forge/loot_modifiers/global_loot_modifiers.json"));
        assertEquals("data/x/tinkering/modifiers/a.json", DataTranslator.mapDataPath("data/x/tinkering/modifiers/a.json"));
        assertEquals("c:sands/red", ForgeTags.map("forge:sand/red"));
        assertEquals("c:ingots/copper", ForgeTags.map("forge:ingots/copper"));
        assertEquals("minecraft:skulls", ForgeTags.map("forge:heads"));
    }

    @Test
    void recipeRules() {
        DataTranslator.Result r = run(
                "data/x/recipes/cast.json", """
                {"conditions":[{"type":"forge:mod_loaded","modid":"create"}],
                 "type":"tconstruct:casting_table",
                 "cast":{"type":"tconstruct:material","item":"tconstruct:ingot_cast"},
                 "fluid":{"tag":"forge:molten_tin","amount":90},
                 "result":"x:tin_part"}""",
                "data/x/recipes/shaped.json", """
                {"type":"minecraft:crafting_shaped","pattern":["#"],"key":{"#":{"tag":"forge:ingots/tin"}},
                 "result":{"item":"x:thing","count":2,"nbt":"{display:{Name:'{\\"text\\":\\"Hi\\"}'},tic_materials:[\\"x:tin\\"],Material:\\"x:steel\\"}"}}""",
                "data/x/recipes/stone.json", """
                {"type":"minecraft:stonecutting","ingredient":{"item":"minecraft:stone"},"result":"x:brick","count":4}""");
        JsonObject cast = json(r, "data/x/recipe/cast.json");
        assertTrue(cast.has("neoforge:conditions"));
        assertEquals("neoforge:mod_loaded", cast.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals("tconstruct:ingot_cast", cast.getAsJsonObject("cast").getAsJsonObject("match").get("item").getAsString());
        assertFalse(cast.getAsJsonObject("cast").has("item"));
        assertEquals("c:molten_tin", cast.getAsJsonObject("fluid").get("tag").getAsString());
        assertEquals("x:tin_part", cast.get("result").getAsString(), "Tinkers outputs keep their format");

        JsonObject shaped = json(r, "data/x/recipe/shaped.json");
        assertEquals("c:ingots/tin", shaped.getAsJsonObject("key").getAsJsonObject("#").get("tag").getAsString());
        JsonObject res = shaped.getAsJsonObject("result");
        assertEquals("x:thing", res.get("id").getAsString());
        JsonObject comps = res.getAsJsonObject("components");
        assertEquals("{\"text\":\"Hi\"}", comps.get("minecraft:custom_name").getAsString());
        assertEquals("x:tin", comps.getAsJsonObject("tconstruct:tool_data").getAsJsonArray("tic_materials").get(0).getAsString());
        assertEquals("x:steel", comps.getAsJsonObject("minecraft:custom_data").get("Material").getAsString());

        JsonObject stone = json(r, "data/x/recipe/stone.json");
        assertEquals("x:brick", stone.getAsJsonObject("result").get("id").getAsString());
        assertEquals(4, stone.getAsJsonObject("result").get("count").getAsInt());
        assertFalse(stone.has("count"));
        assertTrue(r.untranslatable().isEmpty(), r.untranslatable().toString());
    }

    @Test
    void conditionalAlternativesAreSplit() {
        DataTranslator.Result r = run("data/x/recipes/alloy.json", """
                {"type":"forge:conditional","recipes":[
                  {"conditions":[{"type":"tconstruct:config","prop":"cheap"}],"recipe":{"type":"tconstruct:alloy","temperature":1}},
                  {"conditions":[{"type":"forge:true"}],"recipe":{"type":"tconstruct:alloy","temperature":2}}]}""");
        JsonObject first = json(r, "data/x/recipe/alloy.json");
        JsonObject second = json(r, "data/x/recipe/alloy_bridge_alt2.json");
        assertEquals(1, first.get("temperature").getAsInt());
        assertEquals("tconstruct:config", first.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals(2, second.get("temperature").getAsInt());
        JsonObject not = second.getAsJsonArray("neoforge:conditions").get(1).getAsJsonObject();
        assertEquals("neoforge:not", not.get("type").getAsString());
        assertEquals("tconstruct:config", not.getAsJsonObject("value").get("type").getAsString());
        assertEquals("neoforge:true", second.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("type").getAsString());
    }

    @Test
    void tinkersLootAdvancementTagRules() {
        DataTranslator.Result r = run(
                "data/x/tinkering/modifiers/m.json", """
                {"modules":[{"type":"tconstruct:attribute","attribute":"forge:entity_reach","operation":"multiply_base","amount":0.1}],
                 "condition":{"type":"forge:or","values":[{"type":"forge:mod_loaded","modid":"a"}]}}""",
                "data/x/loot_tables/blocks/b.json", """
                {"pools":[{"entries":[{"type":"minecraft:item","name":"x:b","functions":[{"function":"minecraft:copy_nbt","source":"block_entity","ops":[]}],
                  "conditions":[{"condition":"minecraft:match_tool","predicate":{"enchantments":[{"enchantment":"minecraft:silk_touch","levels":{"min":1}}]}},
                                {"condition":"forge:can_tool_perform_action","action":"shears_dig"}]}]}]}""",
                "data/x/advancements/a.json", """
                {"display":{"icon":{"item":"x:icon","nbt":"{Damage:0,tic_broken:0b,tic_materials:[\\"x:a\\"]}"},"title":"t","description":"d"},
                 "criteria":{"has":{"trigger":"minecraft:inventory_changed","conditions":{"items":[{"tag":"forge:ingots/tin"}]}}}}""",
                "data/forge/tags/items/ingots/tin.json", "{\"values\":[\"x:tin_ingot\",\"#forge:ingots/other\"]}",
                "data/c/tags/items/ingots/tin.json", "{\"values\":[\"y:tin_ingot\"]}");
        JsonObject mod = json(r, "data/x/tinkering/modifiers/m.json");
        JsonObject module = mod.getAsJsonArray("modules").get(0).getAsJsonObject();
        assertEquals("add_multiplied_base", module.get("operation").getAsString());
        assertEquals("minecraft:player.entity_interaction_range", module.get("attribute").getAsString());
        assertEquals("neoforge:or", mod.getAsJsonObject("condition").get("type").getAsString());

        JsonObject entry = json(r, "data/x/loot_table/blocks/b.json").getAsJsonArray("pools").get(0).getAsJsonObject()
                .getAsJsonArray("entries").get(0).getAsJsonObject();
        assertEquals("minecraft:copy_custom_data", entry.getAsJsonArray("functions").get(0).getAsJsonObject().get("function").getAsString());
        JsonObject tool = entry.getAsJsonArray("conditions").get(0).getAsJsonObject().getAsJsonObject("predicate");
        assertEquals("minecraft:silk_touch", tool.getAsJsonObject("predicates").getAsJsonArray("minecraft:enchantments").get(0)
                .getAsJsonObject().get("enchantments").getAsString());
        JsonObject ability = entry.getAsJsonArray("conditions").get(1).getAsJsonObject();
        assertEquals("neoforge:can_item_perform_ability", ability.get("condition").getAsString());
        assertEquals("shears_dig", ability.get("ability").getAsString());

        JsonObject adv = json(r, "data/x/advancement/a.json");
        JsonObject icon = adv.getAsJsonObject("display").getAsJsonObject("icon");
        assertEquals("x:icon", icon.get("id").getAsString());
        assertEquals("x:a", icon.getAsJsonObject("components").getAsJsonObject("tconstruct:tool_data").getAsJsonArray("tic_materials").get(0).getAsString());
        assertFalse(icon.getAsJsonObject("components").has("minecraft:damage"));
        assertEquals("#c:ingots/tin", adv.getAsJsonObject("criteria").getAsJsonObject("has").getAsJsonObject("conditions")
                .getAsJsonArray("items").get(0).getAsJsonObject().get("items").getAsString());

        JsonObject tag = json(r, "data/c/tags/item/ingots/tin.json");
        String values = tag.getAsJsonArray("values").toString();
        assertTrue(values.contains("x:tin_ingot") && values.contains("y:tin_ingot") && values.contains("#c:ingots/other"), values);
        assertEquals(1, r.stats().mergedTags());
    }

    @Test
    void reportsWhatItCannotTranslate() {
        DataTranslator.Result r = run(
                "data/x/recipes/nbt.json", "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"type\":\"forge:partial_nbt\",\"item\":\"x:a\",\"nbt\":{}}],\"result\":{\"item\":\"x:b\"}}",
                "data/x/recipes/broken.json", "{ not json",
                "assets/x/models/item/a.json", "{\"loader\":\"forge:composite\",\"parent\":\"forge:item/default\"}");
        assertEquals(2, r.stats().untranslatableFiles());
        assertTrue(r.untranslatable().stream().anyMatch(i -> i.path().endsWith("nbt.json") && i.message().contains("partial NBT")));
        JsonObject model = json(r, "assets/x/models/item/a.json");
        assertEquals("neoforge:composite", model.get("loader").getAsString());
        assertEquals("neoforge:item/default", model.get("parent").getAsString());
    }
}
