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
    void iceAndFireCommunityEditionIds() {
        // Tinkers' Compatibility's Ice and Fire data: Community Edition renamed these items, the rest kept their ids
        DataTranslator.Result r = run(
                "data/tcompat/recipes/melt.json", """
                {"type":"tconstruct:melting","ingredient":[{"item":"iceandfire:dragonarmor_dragonsteel_ice_head"},
                 {"item":"iceandfire:dragonarmor_dragonsteel_ice_neck"}],"result":{"fluid":"x:molten","amount":90},"temperature":900,"time":90}""",
                "data/tcompat/recipes/scales.json", """
                {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"iceandfire:armor_amythest_boots"}],
                 "result":{"item":"iceandfire:dragonscales_amythest","count":4}}""",
                "data/tcompat/recipes/material.json", """
                {"type":"tconstruct:material","ingredient":{"item":"iceandfire:dragonscale_amythest"},
                 "leftover":"iceandfire:dragonscales_amythest","material":"tcompat:lightning_dragon_scale#amethyst","needed":1,"value":9}""",
                "data/tcompat/tags/items/scales.json", """
                {"values":["iceandfire:dragonscales_amythest","iceandfire:dragonscales_red","iceandfire:amythest_gem"]}""");
        JsonObject melt = json(r, "data/tcompat/recipe/melt.json");
        assertEquals("iceandfire:dragonarmor_dragon_steel_ice_head", melt.getAsJsonArray("ingredient").get(0).getAsJsonObject().get("item").getAsString());
        assertEquals("iceandfire:dragonarmor_dragon_steel_ice_neck", melt.getAsJsonArray("ingredient").get(1).getAsJsonObject().get("item").getAsString());
        JsonObject scales = json(r, "data/tcompat/recipe/scales.json");
        assertEquals("iceandfire:armor_amethyst_boots", scales.getAsJsonArray("ingredients").get(0).getAsJsonObject().get("item").getAsString());
        assertEquals("iceandfire:dragonscales_amethyst", scales.getAsJsonObject("result").get("id").getAsString());
        JsonObject material = json(r, "data/tcompat/recipe/material.json");
        assertEquals("iceandfire:dragonscale_amethyst", material.getAsJsonObject("ingredient").get("item").getAsString());
        assertEquals("iceandfire:dragonscales_amethyst", material.get("leftover").getAsString());
        com.google.gson.JsonArray tag = json(r, "data/tcompat/tags/item/scales.json").getAsJsonArray("values");
        assertEquals("iceandfire:dragonscales_amethyst", tag.get(0).getAsString());
        assertEquals("iceandfire:dragonscales_red", tag.get(1).getAsString());
        assertEquals("iceandfire:amythest_gem", tag.get(2).getAsString(), "the gem kept Ice and Fire's spelling");
    }

    @Test
    void ironsSpellsArcaneSalvageIsMithril() {
        // Tinkers' Spellbooks' modifier recipe: Iron's Spells for 1.21.1 has no arcane salvage, its own recipes use mithril there
        DataTranslator.Result r = run(
                "data/tinkers_spellbooks/recipes/insight.json", """
                {"type":"tconstruct:modifier","inputs":[{"item":"irons_spellbooks:arcane_salvage"},{"item":"irons_spellbooks:cinder_essence"}],
                 "result":"tinkers_spellbooks:archmage_insight","level":1,"tools":{"tag":"tinkers_spellbooks:modifiable/spellcasting"}}""");
        JsonObject recipe = json(r, "data/tinkers_spellbooks/recipe/insight.json");
        assertEquals("irons_spellbooks:mithril_ingot", recipe.getAsJsonArray("inputs").get(0).getAsJsonObject().get("item").getAsString());
        assertEquals("irons_spellbooks:cinder_essence", recipe.getAsJsonArray("inputs").get(1).getAsJsonObject().get("item").getAsString());
    }

    @Test
    void constructsCastingIronsSpellsNames() {
        // Construct's Casting: arcane debris is mithril ore on 1.21.1, the cinderous rarity is an enum extension with a new name
        DataTranslator.Result r = run(
                "data/constructs_casting/recipes/smeltery/melting/metal/arcane_salvage/ore.json", """
                {"type":"tconstruct:melting","ingredient":{"item":"irons_spellbooks:arcane_debris"},
                 "result":{"amount":60,"fluid":"constructs_casting:molten_mithril"},"temperature":1175,"time":40}""");
        JsonObject recipe = json(r, "data/constructs_casting/recipe/smeltery/melting/metal/arcane_salvage/ore.json");
        assertEquals("irons_spellbooks:mithril_ore", recipe.getAsJsonObject("ingredient").get("item").getAsString());
        DataTranslator.Result m = run(
                "data/constructs_casting/tinkering/modifiers/combustive.json", """
                {"level_display":"tconstruct:default","modules":[{"type":"tconstruct:rarity","rarity":"irons_spellbooks_cinderous"}]}""");
        JsonObject modifier = json(m, "data/constructs_casting/tinkering/modifiers/combustive.json");
        assertEquals("irons_spellbooks_rarity_cinderous", modifier.getAsJsonArray("modules").get(0).getAsJsonObject().get("rarity").getAsString());
    }

    @Test
    void regionsUnexploredRenames() {
        // Tinkers' Unexplored: Regions Unexplored for 1.21.1 replaced mauve wood with wisteria, dropped _item from the magnolia
        // log tag and renamed the alpha oak plank texture
        DataTranslator.Result r = run(
                "data/tinkers_unexplored/recipes/materials/wood/logs/mauve_from_logs.json", """
                {"type":"tconstruct:material","ingredient":{"tag":"regions_unexplored:mauve_logs"},"material":"tconstruct:wood#mauve","needed":1,"value":4}""",
                "data/tinkers_unexplored/recipes/materials/wood/logs/magnolia_from_logs.json", """
                {"type":"tconstruct:material","ingredient":{"tag":"regions_unexplored:magnolia_logs_item"},"material":"tconstruct:wood#magnolia","needed":1,"value":4}""",
                "data/tinkers_unexplored/recipes/materials/wood/planks/mauve_from_planks.json", """
                {"type":"tconstruct:material","ingredient":{"item":"regions_unexplored:mauve_planks"},"material":"tconstruct:wood#mauve","needed":1,"value":1}""",
                "data/tconstruct/tags/items/wood_variants/planks.json", """
                {"replace":false,"values":["regions_unexplored:mauve_planks","regions_unexplored:pine_planks","#regions_unexplored:mauve_logs"]}""",
                "assets/tconstruct/tinkering/materials/wood/alpha.json", """
                {"texture":"tconstruct:wood_alpha","generator":{"transformer":{"type":"tconstruct:grey_to_sprite",
                 "palette":[{"grey":63,"path":"regions_unexplored:block/alpha_oak_planks"}]}}}""");
        assertEquals("regions_unexplored:wisteria_logs",
                json(r, "data/tinkers_unexplored/recipe/materials/wood/logs/mauve_from_logs.json").getAsJsonObject("ingredient").get("tag").getAsString());
        assertEquals("regions_unexplored:magnolia_logs",
                json(r, "data/tinkers_unexplored/recipe/materials/wood/logs/magnolia_from_logs.json").getAsJsonObject("ingredient").get("tag").getAsString());
        assertEquals("regions_unexplored:wisteria_planks",
                json(r, "data/tinkers_unexplored/recipe/materials/wood/planks/mauve_from_planks.json").getAsJsonObject("ingredient").get("item").getAsString());
        String tag = json(r, "data/tconstruct/tags/item/wood_variants/planks.json").toString();
        assertTrue(tag.contains("\"regions_unexplored:wisteria_planks\"") && tag.contains("\"#regions_unexplored:wisteria_logs\"")
                && tag.contains("\"regions_unexplored:pine_planks\"") && !tag.contains("mauve"), tag);
        String palette = new String(r.files().get("assets/tconstruct/tinkering/materials/wood/alpha.json"), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(palette.contains("\"regions_unexplored:block/alpha_planks\"") && !palette.contains("alpha_oak_planks"), palette);
    }

    @Test
    void iceAndFireDragonForge() {
        // Extended Tinker's dragon armor cores: Ice and Fire: Community Edition names the fields dragonType and cookTime
        DataTranslator.Result r = run(
                "data/extended_tinker/recipes/dragon_forge/core.json", """
                {"type":"iceandfire:dragonforge","dragon_type":"ice","cook_time":2024,"input":{"item":"iceandfire:dragonarmor_silver_head"},
                 "blood":{"item":"minecraft:dragon_breath"},"result":{"item":"extended_tinker:dragon_armor_core_head","nbt":{"Material":"extended_tinker:dragon_armor_silver"}}}""");
        JsonObject recipe = json(r, "data/extended_tinker/recipe/dragon_forge/core.json");
        assertEquals("ice", recipe.get("dragonType").getAsString());
        assertEquals(2024, recipe.get("cookTime").getAsInt());
        assertFalse(recipe.has("dragon_type") || recipe.has("cook_time"));
        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals("extended_tinker:dragon_armor_core_head", result.get("id").getAsString());
        assertEquals("extended_tinker:dragon_armor_silver",
                result.getAsJsonObject("components").getAsJsonObject("minecraft:custom_data").get("Material").getAsString());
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
                {"type":"minecraft:stonecutting","ingredient":{"item":"minecraft:stone"},"result":"x:brick","count":4}""",
                "data/x/recipes/bare.json", """
                {"type":"crafting_shapeless","ingredients":[{"item":"minecraft:stone"}],"result":{"item":"x:mix"}}""");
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
        JsonObject bare = json(r, "data/x/recipe/bare.json");
        assertEquals("minecraft:crafting_shapeless", bare.get("type").getAsString());
        assertEquals("x:mix", bare.getAsJsonObject("result").get("id").getAsString());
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

    @Test
    void farmersDelightRecipes() {
        DataTranslator.Result r = run(
            "data/k/recipes/cooking/soup.json", "{\"type\": \"farmersdelight:cooking\", \"ingredients\": [{\"tag\": \"forge:milk\"}], \"result\": {\"item\": \"k:soup\"}}",
            "data/k/recipes/cutting/ham.json", "{\"type\": \"farmersdelight:cutting\", \"ingredients\": [{\"item\": \"k:ham\"}], "
                + "\"tool\": {\"tag\": \"forge:tools/knives\"}, \"result\": [{\"item\": \"k:slice\", \"count\": 2}, {\"item\": \"k:bone\", \"chance\": 0.5}]}",
            "data/k/recipes/cutting/log.json", "{\"type\": \"farmersdelight:cutting\", \"ingredients\": [{\"item\": \"k:log\"}], "
                + "\"tool\": {\"type\": \"farmersdelight:tool_action\", \"action\": \"axe_strip\"}, \"sound\": \"minecraft:item.axe.strip\", \"result\": [{\"item\": \"k:bark\"}]}",
            "data/k/recipes/cooking/stew.json", "{\"type\": \"farmersdelight:cooking\", \"ingredients\": [], \"container\": {\"item\": \"minecraft:bowl\"}, \"result\": {\"item\": \"k:stew\"}}",
            "data/k/advancements/recipes/pad.json", "{\"advancements\": [{\"conditions\": [{\"type\": \"forge:mod_loaded\", \"modid\": \"tconstruct\"}], "
                + "\"advancement\": {\"parent\": \"minecraft:recipes/root\", \"criteria\": {\"x\": {\"trigger\": \"minecraft:impossible\"}}}}]}");
        assertEquals("k:soup", json(r, "data/k/recipe/cooking/soup.json").getAsJsonObject("result").get("id").getAsString());
        JsonObject ham = json(r, "data/k/recipe/cutting/ham.json");
        JsonObject slice = ham.getAsJsonArray("result").get(0).getAsJsonObject();
        assertEquals("k:slice", slice.getAsJsonObject("item").get("id").getAsString());
        assertEquals(2, slice.getAsJsonObject("item").get("count").getAsInt());
        JsonObject bone = ham.getAsJsonArray("result").get(1).getAsJsonObject();
        assertEquals(0.5, bone.get("chance").getAsDouble());
        assertEquals("k:bone", bone.getAsJsonObject("item").get("id").getAsString());
        assertEquals("c:tools/knife", ham.getAsJsonObject("tool").get("tag").getAsString());
        JsonObject log = json(r, "data/k/recipe/cutting/log.json");
        assertEquals("farmersdelight:item_ability", log.getAsJsonObject("tool").get("type").getAsString());
        assertEquals("minecraft:item.axe.strip", log.getAsJsonObject("sound").get("sound_id").getAsString());
        assertEquals("minecraft:bowl", json(r, "data/k/recipe/cooking/stew.json").getAsJsonObject("container").get("id").getAsString());
        JsonObject pad = json(r, "data/k/advancement/recipes/pad.json");
        assertTrue(pad.has("criteria"), pad.toString());
        assertEquals("neoforge:mod_loaded", pad.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("type").getAsString());
    }

    @Test
    void createRecipes() {
        DataTranslator.Result r = run(
            "data/k/recipes/filling/pie.json", "{\"type\": \"create:filling\", \"ingredients\": [{\"item\": \"k:crust\"}, {\"fluidTag\": \"forge:molten_gold\", \"amount\": 90}], \"results\": [{\"item\": \"k:pie\"}]}",
            "data/k/recipes/mixing/tea.json", "{\"type\": \"create:mixing\", \"heatRequirement\": \"heated\", \"ingredients\": [{\"fluid\": \"minecraft:water\", \"amount\": 250}], "
                + "\"results\": [{\"fluid\": \"k:tea\", \"amount\": 500}, {\"item\": \"k:leaf\", \"count\": 2, \"chance\": 0.5}]}");
        JsonObject pie = json(r, "data/k/recipe/filling/pie.json");
        assertEquals("k:pie", pie.getAsJsonArray("results").get(0).getAsJsonObject().get("id").getAsString());
        JsonObject fluid = pie.getAsJsonArray("ingredients").get(1).getAsJsonObject();
        assertEquals("neoforge:tag", fluid.get("type").getAsString());
        assertEquals("c:molten_gold", fluid.get("tag").getAsString());
        JsonObject tea = json(r, "data/k/recipe/mixing/tea.json");
        assertEquals("heated", tea.get("heat_requirement").getAsString());
        assertEquals("neoforge:single", tea.getAsJsonArray("ingredients").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals("k:tea", tea.getAsJsonArray("results").get(0).getAsJsonObject().get("id").getAsString());
        assertEquals(500, tea.getAsJsonArray("results").get(0).getAsJsonObject().get("amount").getAsInt());
        assertEquals(0.5, tea.getAsJsonArray("results").get(1).getAsJsonObject().get("chance").getAsDouble());
    }

    @Test
    void conditionalRootConditionsAreKept() {
        DataTranslator.Result r = run("data/x/recipes/melt.json", """
                {"type":"forge:conditional","conditions":[{"type":"forge:mod_loaded","modid":"create"}],"recipes":[
                  {"conditions":[{"type":"forge:true"}],"recipe":{"type":"tconstruct:melting","temperature":1}},
                  {"conditions":[{"type":"tconstruct:config","prop":"x"}],"recipe":{"type":"tconstruct:melting","temperature":2}}]}""",
                "data/x/recipes/alloy2.json", """
                {"type":"forge:conditional","conditions":[{"type":"forge:mod_loaded","modid":"create"}],"recipes":[
                  {"conditions":[{"type":"tconstruct:config","prop":"cheap"}],"recipe":{"type":"tconstruct:alloy","temperature":1}},
                  {"conditions":[{"type":"forge:true"}],"recipe":{"type":"tconstruct:alloy","temperature":2}}]}""");
        JsonObject melt = json(r, "data/x/recipe/melt.json");
        assertEquals(1, melt.get("temperature").getAsInt());
        com.google.gson.JsonArray mc = melt.getAsJsonArray("neoforge:conditions");
        assertEquals(1, mc.size(), mc.toString());
        assertEquals("neoforge:mod_loaded", mc.get(0).getAsJsonObject().get("type").getAsString());
        assertFalse(r.files().containsKey("data/x/recipe/melt_bridge_alt2.json"), "an alternative after an unconditional one never loads");
        JsonObject second = json(r, "data/x/recipe/alloy2_bridge_alt2.json");
        assertEquals("neoforge:mod_loaded", second.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("type").getAsString());
        assertTrue(r.untranslatable().isEmpty(), r.untranslatable().toString());
    }
}
