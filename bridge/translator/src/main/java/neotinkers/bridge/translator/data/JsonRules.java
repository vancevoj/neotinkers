package neotinkers.bridge.translator.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import neotinkers.bridge.translator.data.DataTranslator.Issue;
import neotinkers.bridge.translator.data.DataTranslator.Severity;
import neotinkers.bridge.translator.util.Json;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The JSON level rules of {@link DataTranslator}. Mutates a parsed copy and records what it changed. */
final class JsonRules {
    enum Category { RECIPE, TAG, LOOT_TABLE, LOOT_MODIFIER, LOOT_FUNCTION, LOOT_CONDITION, ADVANCEMENT, TINKERING, MANTLE, NEOFORGE, WORLDGEN, GENERIC, MODEL }

    /** Per file state. */
    static final class Ctx {
        final String path;
        final String newPath;
        final Category category;
        final List<Issue> issues = new ArrayList<>();
        boolean changed;
        int forgeTagRefs;

        Ctx(String path, String newPath, Category category) {
            this.path = path;
            this.newPath = newPath;
            this.category = category;
        }

        void issue(Severity s, String msg) {
            for (Issue i : issues) {
                if (i.message().equals(msg)) {
                    return;
                }
            }
            issues.add(new Issue(path, s, msg));
        }
    }

    /** Forge condition, ingredient and biome modifier types with a direct NeoForge equivalent. */
    static final Map<String, String> TYPE_RENAMES = Map.ofEntries(
            Map.entry("forge:mod_loaded", "neoforge:mod_loaded"),
            Map.entry("forge:item_exists", "neoforge:item_exists"),
            Map.entry("forge:tag_empty", "neoforge:tag_empty"),
            Map.entry("forge:not", "neoforge:not"),
            Map.entry("forge:and", "neoforge:and"),
            Map.entry("forge:or", "neoforge:or"),
            Map.entry("forge:true", "neoforge:true"),
            Map.entry("forge:false", "neoforge:false"),
            Map.entry("forge:intersection", "neoforge:intersection"),
            Map.entry("forge:difference", "neoforge:difference"),
            Map.entry("forge:compound", "neoforge:compound"),
            Map.entry("forge:add_features", "neoforge:add_features"),
            Map.entry("forge:remove_features", "neoforge:remove_features"),
            Map.entry("forge:add_spawns", "neoforge:add_spawns"),
            Map.entry("forge:remove_spawns", "neoforge:remove_spawns"),
            Map.entry("forge:add_carvers", "neoforge:add_carvers"),
            Map.entry("forge:remove_carvers", "neoforge:remove_carvers"),
            Map.entry("forge:none", "neoforge:none"),
            Map.entry("forge:any", "neoforge:any"),
            Map.entry("forge:add_loot_table_modifier", "neoforge:add_table"));

    /** Forge types that need a semantic conversion this translator does not attempt. */
    static final Map<String, String> TYPE_UNTRANSLATABLE = Map.of(
            "forge:nbt", "strict NBT ingredient (1.21 uses data components)",
            "forge:partial_nbt", "partial NBT ingredient (1.21 uses data components)");

    static final Map<String, String> LOOT_CONDITION_RENAMES = Map.of(
            "forge:can_tool_perform_action", "neoforge:can_item_perform_ability",
            "forge:loot_table_id", "neoforge:loot_table_id");

    static final Map<String, String> ATTRIBUTE_RENAMES = Map.of(
            "forge:block_reach", "minecraft:player.block_interaction_range",
            "forge:entity_reach", "minecraft:player.entity_interaction_range",
            // Forge 1.20.1 aliases of the two reach attributes
            "forge:attack_range", "minecraft:player.entity_interaction_range",
            "forge:reach_distance", "minecraft:player.block_interaction_range",
            "forge:step_height_addition", "minecraft:generic.step_height",
            "forge:entity_gravity", "minecraft:generic.gravity",
            "forge:swim_speed", "neoforge:swim_speed",
            "forge:nametag_distance", "neoforge:nametag_distance");

    static final Map<String, String> OPERATION_RENAMES = Map.of(
            "addition", "add_value",
            "multiply_base", "add_multiplied_base",
            "multiply_total", "add_multiplied_total");

    /** Ids renamed between 1.20.1 and 1.21.1: vanilla, Forge, and mods whose 1.21.1 version renamed content. */
    static final Map<String, String> ID_RENAMES = idRenames();
    /** Rarities other mods add, by their 1.20.1 Forge enum name and their 1.21.1 NeoForge enum extension name (lower case) */
    static final Map<String, String> RARITY_RENAMES = Map.of("irons_spellbooks_cinderous", "irons_spellbooks_rarity_cinderous");

    private static Map<String, String> idRenames() {
        Map<String, String> m = new java.util.HashMap<>(Map.of(
                "minecraft:grass", "minecraft:short_grass",
                "minecraft:scute", "minecraft:turtle_scute",
                "forge:milk", "neoforge:milk",
                "forge:flowing_milk", "neoforge:flowing_milk"));
        // Ice and Fire: Community Edition (the Ice and Fire of 1.21.1) spells the amethyst dragon's scales and armor
        // "amethyst" (Ice and Fire wrote "amythest"; the gem keeps that spelling) and dragonsteel dragon armor "dragon_steel"
        for (String piece : new String[] {"helmet", "chestplate", "leggings", "boots"}) {
            m.put("iceandfire:armor_amythest_" + piece, "iceandfire:armor_amethyst_" + piece);
        }
        m.put("iceandfire:dragonscales_amythest", "iceandfire:dragonscales_amethyst");
        m.put("iceandfire:dragonscale_amythest", "iceandfire:dragonscale_amethyst");
        m.put("iceandfire:dragonegg_amythest", "iceandfire:dragonegg_amethyst");
        for (String element : new String[] {"fire", "ice", "lightning"}) {
            for (String piece : new String[] {"head", "neck", "body", "tail"}) {
                m.put("iceandfire:dragonarmor_dragonsteel_" + element + "_" + piece, "iceandfire:dragonarmor_dragon_steel_" + element + "_" + piece);
            }
        }
        // Iron's Spells 'n Spellbooks for 1.21.1 replaced arcane salvage with mithril: its own recipes take
        // #irons_spellbooks:mithril_material (the mithril ingot) where arcane salvage used to go
        m.put("irons_spellbooks:arcane_salvage", "irons_spellbooks:mithril_ingot");
        // and its arcane debris ore is mithril ore
        m.put("irons_spellbooks:arcane_debris", "irons_spellbooks:mithril_ore");
        // Regions Unexplored for 1.21.1 replaced mauve wood with wisteria wood
        m.put("regions_unexplored:mauve_planks", "regions_unexplored:wisteria_planks");
        return Map.copyOf(m);
    }

    /** Item tags renamed by mods for 1.21.1 (without the #) */
    static final Map<String, String> TAG_RENAMES = Map.of(
            // Regions Unexplored: mauve wood became wisteria wood, and the magnolia log item tag lost its _item suffix
            "regions_unexplored:mauve_logs", "regions_unexplored:wisteria_logs",
            "regions_unexplored:magnolia_logs_item", "regions_unexplored:magnolia_logs");

    /** Block textures renamed by mods for 1.21.1, as written in asset JSON (material render info palettes) */
    static final Map<String, String> TEXTURE_RENAMES = Map.of(
            "regions_unexplored:block/alpha_oak_planks", "regions_unexplored:block/alpha_planks");

    /** Asset JSON (not a model) with renamed textures replaced, or null when nothing was renamed */
    static String renameTextures(String json) {
        String out = json;
        for (Map.Entry<String, String> e : TEXTURE_RENAMES.entrySet()) {
            out = out.replace("\"" + e.getKey() + "\"", "\"" + e.getValue() + "\"");
        }
        return out.equals(json) ? null : out;
    }

    /** Recipe types whose result is a vanilla ItemStack ({@code id} instead of {@code item} since 1.20.5). */
    static final Set<String> VANILLA_RESULT_TYPES = Set.of(
            "minecraft:crafting_shaped", "minecraft:crafting_shapeless", "minecraft:stonecutting",
            "minecraft:smelting", "minecraft:blasting", "minecraft:smoking", "minecraft:campfire_cooking",
            "minecraft:smithing_transform", "mantle:crafting_shaped_retextured",
            "tconstruct:crafting_shaped_materials", "tconstruct:crafting_shapeless_materials", "tconstruct:crafting_shaped_material",
            "farmersdelight:cooking", "create:mechanical_crafting", "jsonmore:shaped_consuming", "jsonmore:shapeless_consuming",
            "iceandfire:dragonforge",
            // Modular Golems golem holder recipes (Tinkers Golem)
            "modulargolems:golem_assemble", "modulargolems:golem_replace_part", "modulargolems:golem_add_slot");

    /** Tinkers ingredients that nest the wrapped vanilla ingredient under {@code match} in 1.21. */
    static final Set<String> NESTED_MATCH_INGREDIENTS = Set.of("tconstruct:material", "tconstruct:no_container");

    private JsonRules() {
    }

    static JsonElement apply(JsonElement root, Ctx ctx) {
        JsonElement r = root.deepCopy();
        if (r.isJsonObject()) {
            JsonObject o = r.getAsJsonObject();
            // a recipe type without a namespace is a Minecraft one ("crafting_shapeless"); spelled out, the rules below match it
            String rootType = ctx.category == Category.RECIPE ? Json.str(o, "type") : null;
            if (rootType != null && !rootType.isEmpty() && rootType.indexOf(':') < 0) {
                o.addProperty("type", "minecraft:" + rootType);
                ctx.changed = true;
            }
            if (ctx.category == Category.RECIPE && "forge:conditional".equals(Json.str(o, "type"))) {
                JsonObject flat = flattenConditional(o, ctx, "recipes", "recipe");
                if (flat != null) {
                    o = flat;
                    r = flat;
                    ctx.changed = true;
                }
            }
            // Forge's conditional advancement: {"advancements": [{"conditions": [...], "advancement": {...}}]}
            if (ctx.category == Category.ADVANCEMENT && o.has("advancements") && !o.has("criteria")) {
                JsonObject flat = flattenConditional(o, ctx, "advancements", "advancement");
                if (flat != null) {
                    o = flat;
                    r = flat;
                    ctx.changed = true;
                }
            }
            loadingConditions(o, ctx);
            if (ctx.category == Category.RECIPE) {
                recipeResult(o, ctx);
                iceAndFireDragonForge(o, ctx);
                farmersDelightCutting(o, ctx);
                createRecipe(o, ctx);
                golemPartMaterial(o, ctx);
            }
            if (ctx.category == Category.ADVANCEMENT) {
                advancement(o, ctx);
            }
            if (ctx.category == Category.TAG) {
                tagReplaceFlag(o, ctx);
            }
        }
        walk(r, null, ctx);
        leftovers(r, ctx);
        return r;
    }

    // ---------------------------------------------------------------- top level

    /**
     * A tag's {@code replace} written as text ({@code "false"}): 1.20.1's codec fell back to the default when an optional
     * field did not parse, 1.21.1's rejects the whole tag. Text true or false becomes the boolean it meant.
     */
    private static void tagReplaceFlag(JsonObject o, Ctx ctx) {
        JsonElement r = o.get("replace");
        if (r != null && r.isJsonPrimitive() && r.getAsJsonPrimitive().isString()) {
            String v = r.getAsString().trim();
            if (v.equalsIgnoreCase("true") || v.equalsIgnoreCase("false")) {
                o.addProperty("replace", Boolean.parseBoolean(v));
            } else {
                o.remove("replace");
            }
            ctx.changed = true;
        }
    }

    /** Top level {@code conditions} with loading conditions (entries carry {@code type}) become neoforge:conditions. */
    private static void loadingConditions(JsonObject o, Ctx ctx) {
        // Mantle 1.20.1 recipes could carry one loading condition under "condition"; NeoForge only reads its own key
        if (ctx.category == Category.RECIPE && o.has("condition") && o.get("condition").isJsonObject()
                && o.getAsJsonObject("condition").has("type")) {
            JsonObject cond = o.remove("condition").getAsJsonObject();
            JsonArray list = Json.array(o, "neoforge:conditions");
            if (list == null) {
                list = new JsonArray();
                o.add("neoforge:conditions", list);
            }
            list.add(cond);
            ctx.changed = true;
        }
        // Tinkers' own JSON (fluid effects, mob equipment, ...) uses a "conditions" field of its own that kept its name
        for (String key : ctx.category == Category.TINKERING ? List.of("forge:conditions") : List.of("conditions", "forge:conditions")) {
            JsonArray a = Json.array(o, key);
            if (a == null || a.isEmpty()) {
                continue;
            }
            boolean loading = true;
            for (JsonElement e : a) {
                if (!e.isJsonObject() || !e.getAsJsonObject().has("type") || e.getAsJsonObject().has("condition")) {
                    loading = false;
                }
            }
            if (loading) {
                renameKey(o, key, "neoforge:conditions");
                ctx.changed = true;
            }
        }
    }

    private static JsonObject flattenConditional(JsonObject o, Ctx ctx, String listKey, String entryKey) {
        JsonArray entries = Json.array(o, listKey);
        if (entries == null || entries.isEmpty() || !entries.get(0).isJsonObject()) {
            ctx.issue(Severity.UNTRANSLATABLE, "forge:conditional " + entryKey + " without alternatives");
            return null;
        }
        JsonObject first = entries.get(0).getAsJsonObject();
        JsonArray conds = Json.array(first, "conditions");
        // Forge used the first alternative whose conditions hold: after an unconditional one the rest never load
        boolean firstAlways = conds == null || conds.asList().stream().allMatch(JsonRules::isTrueCondition);
        if (entries.size() > 1 && !firstAlways) {
            ctx.issue(Severity.UNTRANSLATABLE, "forge:conditional " + entryKey + " with " + entries.size()
                    + " alternatives: NeoForge 1.21 has no equivalent, only the first alternative was kept");
        }
        JsonObject inner = Json.obj(first, entryKey);
        if (inner == null) {
            ctx.issue(Severity.UNTRANSLATABLE, "forge:conditional entry without " + entryKey);
            return null;
        }
        JsonObject out = new JsonObject();
        // the conditions next to the alternatives apply to all of them (Forge checked them before reading the recipe)
        JsonArray all = new JsonArray();
        JsonArray rootConds = Json.array(o, "conditions");
        if (rootConds != null) {
            all.addAll(rootConds);
        }
        if (conds != null) {
            for (JsonElement c : conds) {
                if (!isTrueCondition(c)) {
                    all.add(c);
                }
            }
        }
        if (!all.isEmpty()) {
            out.add("neoforge:conditions", all);
        }
        for (Map.Entry<String, JsonElement> e : inner.entrySet()) {
            if (!e.getKey().equals("conditions")) {
                out.add(e.getKey(), e.getValue());
            }
        }
        return out;
    }

    private static boolean isTrueCondition(JsonElement c) {
        if (!c.isJsonObject()) {
            return false;
        }
        String t = Json.str(c.getAsJsonObject(), "type");
        return "forge:true".equals(t) || "neoforge:true".equals(t);
    }

    /** Create recipe keys that went from camelCase to snake_case for 1.21.1 */
    private static final Map<String, String> CREATE_KEYS = Map.of(
            "heatRequirement", "heat_requirement",
            "processingTime", "processing_time",
            "keepHeldItem", "keep_held_item",
            "transitionalItem", "transitional_item",
            "acceptMirrored", "accept_mirrored");

    /**
     * Create processing recipes: results are {@code {id, count, chance}} (items) or {@code {id, amount}} (fluids) instead of
     * {@code {item, ...}} and {@code {fluid, amount}}; fluid ingredients are NeoForge sized fluid ingredients
     * ({@code neoforge:single} or {@code neoforge:tag}) instead of {@code {fluid, amount}} and {@code {fluidTag, amount}}.
     */
    private static void createRecipe(JsonObject o, Ctx ctx) {
        String type = Json.str(o, "type");
        if (type == null || !type.startsWith("create:")) {
            return;
        }
        for (Map.Entry<String, String> k : CREATE_KEYS.entrySet()) {
            if (o.has(k.getKey()) && !o.has(k.getValue())) {
                o.add(k.getValue(), o.remove(k.getKey()));
                ctx.changed = true;
            }
        }
        JsonArray results = Json.array(o, "results");
        if (results != null) {
            for (JsonElement e : results) {
                if (!e.isJsonObject()) {
                    continue;
                }
                JsonObject r = e.getAsJsonObject();
                if (Json.isString(r.get("item"))) {
                    r.add("id", r.remove("item"));
                    if (r.has("nbt")) {
                        itemStack(r, ctx, "Create result", false);
                    }
                    ctx.changed = true;
                } else if (Json.isString(r.get("fluid"))) {
                    r.add("id", r.remove("fluid"));
                    ctx.changed = true;
                }
            }
        }
        JsonArray ingredients = Json.array(o, "ingredients");
        if (ingredients != null) {
            for (JsonElement e : ingredients) {
                if (!e.isJsonObject()) {
                    continue;
                }
                JsonObject i = e.getAsJsonObject();
                if (Json.isString(i.get("fluidTag"))) {
                    i.addProperty("type", "neoforge:tag");
                    i.add("tag", i.remove("fluidTag"));
                    ctx.changed = true;
                } else if (Json.isString(i.get("fluid")) && i.has("amount") && !i.has("type")) {
                    i.addProperty("type", "neoforge:single");
                    ctx.changed = true;
                }
            }
        }
        // sequenced assembly: each step is a recipe of its own
        JsonArray sequence = Json.array(o, "sequence");
        if (sequence != null) {
            for (JsonElement e : sequence) {
                if (e.isJsonObject()) {
                    createRecipe(e.getAsJsonObject(), ctx);
                }
            }
        }
        JsonElement transitional = o.get("transitional_item");
        if (transitional != null && transitional.isJsonObject() && Json.isString(transitional.getAsJsonObject().get("item"))) {
            transitional.getAsJsonObject().add("id", transitional.getAsJsonObject().remove("item"));
            ctx.changed = true;
        }
    }

    /**
     * Ice and Fire dragon forge recipes (Extended Tinker's dragon armor cores): Ice and Fire: Community Edition, the Ice and
     * Fire of 1.21.1, names the fields {@code dragonType} and {@code cookTime}; the result is a 1.21 item stack (above).
     */
    private static void iceAndFireDragonForge(JsonObject o, Ctx ctx) {
        if (!"iceandfire:dragonforge".equals(Json.str(o, "type"))) {
            return;
        }
        if (o.has("dragon_type") && !o.has("dragonType")) {
            renameKey(o, "dragon_type", "dragonType");
            ctx.changed = true;
        }
        if (o.has("cook_time") && !o.has("cookTime")) {
            renameKey(o, "cook_time", "cookTime");
            ctx.changed = true;
        }
    }

    /**
     * Farmer's Delight cutting board recipes: 1.20.1 results are {@code [{item, count, chance}]} and the tool a
     * {@code farmersdelight:tool_action}; 1.21.1 results wrap the stack, {@code [{item: {id, count}, chance}]}, and the
     * tool is an {@code farmersdelight:item_ability}.
     */
    /**
     * Modular Golems 2 kept a golem part's material in its NBT ({@code golem_material}); Modular Golems 3 keeps it in a data
     * component. Item outputs of Tinkers' recipes that stay in the 1.20.1 {@code item}/{@code nbt} form (Tinkers Golem's cast
     * slime golem cores) carry the material as that component next to the NBT, which Neo Mantle reads.
     */
    private static void golemPartMaterial(JsonElement e, Ctx ctx) {
        if (e instanceof JsonArray a) {
            for (JsonElement x : a) {
                golemPartMaterial(x, ctx);
            }
            return;
        }
        if (!(e instanceof JsonObject o)) {
            return;
        }
        if (Json.isString(o.get("item")) && o.get("nbt") instanceof JsonObject nbt && nbt.has("golem_material")) {
            JsonObject comps = o.get("components") instanceof JsonObject c ? c : new JsonObject();
            comps.add("modulargolems:part_material", nbt.remove("golem_material"));
            o.add("components", comps);
            if (nbt.isEmpty()) {
                o.remove("nbt");
            }
            ctx.changed = true;
            return;
        }
        for (Map.Entry<String, JsonElement> x : o.entrySet()) {
            golemPartMaterial(x.getValue(), ctx);
        }
    }

    private static void farmersDelightCutting(JsonObject o, Ctx ctx) {
        // cooking pot: the container (a bowl) is an item stack
        if ("farmersdelight:cooking".equals(Json.str(o, "type")) && o.has("container") && o.get("container").isJsonObject()) {
            itemStack(o.getAsJsonObject("container"), ctx, "cooking container", false);
        }
        if (!"farmersdelight:cutting".equals(Json.str(o, "type"))) {
            return;
        }
        JsonElement result = o.get("result");
        if (result != null && result.isJsonArray()) {
            for (JsonElement e : result.getAsJsonArray()) {
                if (!e.isJsonObject()) {
                    continue;
                }
                JsonObject entry = e.getAsJsonObject();
                if (!Json.isString(entry.get("item"))) {
                    continue;
                }
                JsonObject stack = new JsonObject();
                stack.addProperty("id", entry.get("item").getAsString());
                if (entry.has("count")) {
                    stack.add("count", entry.remove("count"));
                }
                if (entry.has("nbt")) {
                    stack.add("nbt", entry.remove("nbt"));
                }
                entry.remove("item");
                itemStack(stack, ctx, "cutting result", false);
                entry.add("item", stack);
                ctx.changed = true;
            }
        }
        // the sound is a sound event object now
        if (Json.isString(o.get("sound"))) {
            JsonObject sound = new JsonObject();
            sound.addProperty("sound_id", o.get("sound").getAsString());
            o.add("sound", sound);
            ctx.changed = true;
        }
        JsonElement tool = o.get("tool");
        if (tool != null && tool.isJsonObject() && "farmersdelight:tool_action".equals(Json.str(tool.getAsJsonObject(), "type"))) {
            tool.getAsJsonObject().addProperty("type", "farmersdelight:item_ability");
            ctx.changed = true;
        }
    }

    /**
     * Tinkers' {@code crafting_shaped_materials}: 1.20.1 named its part ingredients by key symbols ({@code "parts": "c"}),
     * Neo Tinkers' reads the ingredients themselves, in the same order.
     */
    private static void shapedMaterialsParts(JsonObject o, Ctx ctx) {
        if (!"tconstruct:crafting_shaped_materials".equals(Json.str(o, "type")) || !Json.isString(o.get("parts")) || !(o.get("key") instanceof JsonObject key)) {
            return;
        }
        com.google.gson.JsonArray parts = new com.google.gson.JsonArray();
        for (char symbol : o.get("parts").getAsString().toCharArray()) {
            JsonElement ingredient = key.get(String.valueOf(symbol));
            if (ingredient == null) {
                return;
            }
            parts.add(ingredient.deepCopy());
        }
        o.add("parts", parts);
        ctx.changed = true;
    }

    private static void recipeResult(JsonObject o, Ctx ctx) {
        shapedMaterialsParts(o, ctx);
        String type = Json.str(o, "type");
        if (type == null || !VANILLA_RESULT_TYPES.contains(type)) {
            return;
        }
        JsonElement res = o.get("result");
        if (Json.isString(res)) {
            JsonObject stack = new JsonObject();
            stack.addProperty("id", res.getAsString());
            if (type.equals("minecraft:stonecutting") && o.has("count") && o.get("count").isJsonPrimitive()) {
                stack.add("count", o.get("count"));
                o.remove("count");
            }
            o.add("result", stack);
            ctx.changed = true;
        } else if (res != null && res.isJsonObject()) {
            itemStack(res.getAsJsonObject(), ctx, "recipe result", false);
        }
    }

    /**
     * {@code {item, count, nbt}} to {@code {id, count, components}}. Known NBT maps to vanilla components, Tinkers
     * {@code tic_*} keys to {@code tconstruct:tool_data}, anything else to {@code minecraft:custom_data} (which is
     * where the planned {@code ItemStack.getTag()} emulation reads from).
     */
    private static void itemStack(JsonObject stack, Ctx ctx, String what, boolean nbtIsCosmetic) {
        if (stack.has("item") && !stack.has("id")) {
            renameKey(stack, "item", "id");
            ctx.changed = true;
        }
        JsonElement nbt = stack.get("nbt");
        if (nbt != null) {
            JsonObject comps = nbtToComponents(nbt, ctx, what);
            if (comps != null) {
                stack.remove("nbt");
                if (!comps.isEmpty()) {
                    stack.add("components", comps);
                }
                ctx.changed = true;
            } else if (nbtIsCosmetic) {
                stack.remove("nbt");
                ctx.changed = true;
                ctx.issue(Severity.WARNING, what + ": unreadable NBT dropped, plain item shown");
            } else {
                ctx.issue(Severity.UNTRANSLATABLE, what + " has NBT that could not be read");
            }
        }
    }

    /** 1.20.1 item NBT (SNBT string or JSON object) to 1.21 data components, null when unreadable. */
    static JsonObject nbtToComponents(JsonElement nbt, Ctx ctx, String what) {
        JsonObject tag;
        try {
            JsonElement t = Json.isString(nbt) ? Snbt.parse(nbt.getAsString()) : nbt.deepCopy();
            if (!t.isJsonObject()) {
                return null;
            }
            tag = t.getAsJsonObject();
        } catch (RuntimeException e) {
            return null;
        }
        JsonObject comps = new JsonObject();
        JsonObject custom = new JsonObject();
        JsonObject tool = new JsonObject();
        for (Map.Entry<String, JsonElement> e : tag.entrySet()) {
            String k = e.getKey();
            JsonElement v = e.getValue();
            switch (k) {
                case "display" -> {
                    if (!v.isJsonObject()) {
                        custom.add(k, v);
                        break;
                    }
                    JsonObject rest = new JsonObject();
                    for (Map.Entry<String, JsonElement> d : v.getAsJsonObject().entrySet()) {
                        switch (d.getKey()) {
                            case "Name" -> comps.add("minecraft:custom_name", d.getValue());
                            case "Lore" -> comps.add("minecraft:lore", d.getValue());
                            case "color" -> {
                                JsonObject dyed = new JsonObject();
                                dyed.add("rgb", d.getValue());
                                comps.add("minecraft:dyed_color", dyed);
                            }
                            default -> rest.add(d.getKey(), d.getValue());
                        }
                    }
                    if (!rest.isEmpty()) {
                        custom.add("display", rest);
                    }
                }
                case "Damage" -> {
                    if (!(v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber() && v.getAsInt() == 0)) {
                        comps.add("minecraft:damage", v);
                    }
                }
                case "Unbreakable" -> comps.add("minecraft:unbreakable", new JsonObject());
                case "CustomModelData" -> comps.add("minecraft:custom_model_data", v);
                case "RepairCost" -> comps.add("minecraft:repair_cost", v);
                // Modular Golems 2 golem part material (Tinkers Golem's cast slime golem cores): a data component in Modular Golems 3
                case "golem_material" -> comps.add("modulargolems:part_material", v);
                default -> {
                    if (k.startsWith("tic_")) {
                        boolean defaultBroken = k.equals("tic_broken") && v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber() && v.getAsInt() == 0;
                        if (!defaultBroken) {
                            tool.add(k, v);
                        }
                    } else {
                        custom.add(k, v);
                    }
                }
            }
        }
        if (!tool.isEmpty()) {
            comps.add("tconstruct:tool_data", tool);
        }
        if (!custom.isEmpty()) {
            comps.add("minecraft:custom_data", custom);
            ctx.issue(Severity.WARNING, what + ": NBT " + custom.keySet() + " moved to minecraft:custom_data (relies on the planned getTag() emulation)");
        }
        return comps;
    }

    private static void advancement(JsonObject o, Ctx ctx) {
        JsonObject display = Json.obj(o, "display");
        JsonObject icon = Json.obj(display, "icon");
        if (icon != null) {
            itemStack(icon, ctx, "advancement icon", true);
        }
        JsonObject criteria = Json.obj(o, "criteria");
        if (criteria == null) {
            return;
        }
        for (Map.Entry<String, JsonElement> c : criteria.entrySet()) {
            JsonObject conds = c.getValue().isJsonObject() ? Json.obj(c.getValue().getAsJsonObject(), "conditions") : null;
            if (conds == null) {
                continue;
            }
            for (String key : List.of("item", "items", "rod", "tool")) {
                JsonElement v = conds.get(key);
                if (v == null) {
                    continue;
                }
                if (v.isJsonObject()) {
                    itemPredicate(v.getAsJsonObject(), ctx);
                } else if (v.isJsonArray()) {
                    for (JsonElement x : v.getAsJsonArray()) {
                        if (x.isJsonObject()) {
                            itemPredicate(x.getAsJsonObject(), ctx);
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- recursive rules

    private static void walk(JsonElement e, String parentKey, Ctx ctx) {
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) {
                JsonElement x = a.get(i);
                if (Json.isString(x)) {
                    String m = mapString(x.getAsString(), parentKey, ctx);
                    if (m != null) {
                        a.set(i, new JsonPrimitive(m));
                    }
                } else {
                    walk(x, parentKey, ctx);
                }
            }
            return;
        }
        if (!e.isJsonObject()) {
            return;
        }
        JsonObject o = e.getAsJsonObject();
        objectRules(o, parentKey, ctx);
        for (Map.Entry<String, JsonElement> m : new ArrayList<>(o.entrySet())) {
            JsonElement v = m.getValue();
            if (Json.isString(v)) {
                String mapped = mapKeyedString(m.getKey(), v.getAsString(), ctx);
                if (mapped != null) {
                    o.addProperty(m.getKey(), mapped);
                    ctx.changed = true;
                }
            } else {
                walk(v, m.getKey(), ctx);
            }
        }
    }

    /** Int and float providers whose range sat in a "value" object until 1.20.5 */
    private static final Set<String> RANGED_PROVIDERS = Set.of("minecraft:uniform", "uniform", "minecraft:biased_to_bottom",
            "biased_to_bottom", "minecraft:clamped_normal", "clamped_normal");

    private static void objectRules(JsonObject o, String parentKey, Ctx ctx) {
        String type = Json.str(o, "type");
        if (type != null && RANGED_PROVIDERS.contains(type) && o.size() == 2 && o.has("value") && o.get("value").isJsonObject()) {
            // {"type": "uniform", "value": {"min_inclusive": 3, "max_inclusive": 4}} -> the range on the provider itself
            JsonObject value = o.remove("value").getAsJsonObject();
            for (Map.Entry<String, JsonElement> v : value.entrySet()) {
                o.add(v.getKey(), v.getValue());
            }
            ctx.changed = true;
        }
        if (type != null) {
            String nt = TYPE_RENAMES.get(type);
            if (nt != null) {
                o.addProperty("type", nt);
                ctx.changed = true;
                type = nt;
            } else if (TYPE_UNTRANSLATABLE.containsKey(type)) {
                ctx.issue(Severity.UNTRANSLATABLE, TYPE_UNTRANSLATABLE.get(type) + " (" + type + ")");
            }
            if (NESTED_MATCH_INGREDIENTS.contains(type) && !o.has("match") && (o.has("item") || o.has("tag"))) {
                JsonObject match = new JsonObject();
                for (String k : List.of("item", "tag")) {
                    if (o.has(k)) {
                        match.add(k, o.remove(k));
                    }
                }
                o.add("match", match);
                ctx.changed = true;
            }
        }
        String cond = Json.str(o, "condition");
        if (cond != null) {
            String nc = LOOT_CONDITION_RENAMES.get(cond);
            if (nc != null) {
                o.addProperty("condition", nc);
                renameKey(o, "action", "ability");
                ctx.changed = true;
            }
            lootCondition(o, cond, ctx);
        }
        String fn = Json.str(o, "function");
        if (fn != null) {
            lootFunction(o, fn, ctx);
        }
        if ("minecraft:loot_table".equals(type) && o.has("name") && !o.has("value")) {
            renameKey(o, "name", "value");
            ctx.changed = true;
        }
        JsonObject typeSpecific = Json.obj(o, "type_specific");
        if (typeSpecific != null) {
            String ts = Json.str(typeSpecific, "type");
            if (ts != null && !ts.contains(":")) {
                typeSpecific.addProperty("type", "minecraft:" + ts);
                ctx.changed = true;
            }
        }
        if ("location".equals(parentKey) && o.has("structure") && !o.has("structures")) {
            renameKey(o, "structure", "structures");
            ctx.changed = true;
        }
        JsonObject equipment = Json.obj(o, "equipment");
        if (equipment != null) {
            for (Map.Entry<String, JsonElement> slot : equipment.entrySet()) {
                if (slot.getValue().isJsonObject()) {
                    itemPredicate(slot.getValue().getAsJsonObject(), ctx);
                }
            }
        }
        // attribute modifier operations only: Tinkers' stat modules have operations of their own with the same names
        if ((ctx.category == Category.TINKERING || fn != null || "modifiers".equals(parentKey)) && Json.isString(o.get("operation"))
                && o.has("attribute")) {
            String op = OPERATION_RENAMES.get(o.get("operation").getAsString());
            if (op != null) {
                o.addProperty("operation", op);
                ctx.changed = true;
            }
        }
        if (ctx.category == Category.TINKERING && "icon".equals(parentKey) && o.has("nbt")) {
            o.remove("nbt");
            ctx.changed = true;
            ctx.issue(Severity.INFO, "station layout icon NBT dropped (Neo Tinkers' renders the icon without it)");
        }
        if (ctx.category == Category.MODEL && Json.isString(o.get("loader"))) {
            String l = o.get("loader").getAsString();
            if (l.startsWith("forge:")) {
                o.addProperty("loader", "neoforge:" + l.substring(6));
                ctx.changed = true;
            }
        }
    }

    private static void lootCondition(JsonObject o, String cond, Ctx ctx) {
        switch (cond) {
            case "minecraft:match_tool" -> {
                JsonObject p = Json.obj(o, "predicate");
                if (p != null) {
                    itemPredicate(p, ctx);
                }
            }
            case "minecraft:random_chance_with_looting" -> {
                if (o.has("chance") && o.has("looting_multiplier")) {
                    double c = o.get("chance").getAsDouble();
                    double m = o.get("looting_multiplier").getAsDouble();
                    JsonObject n = new JsonObject();
                    n.addProperty("condition", "minecraft:random_chance_with_enchanted_bonus");
                    n.addProperty("enchantment", "minecraft:looting");
                    n.addProperty("unenchanted_chance", c);
                    JsonObject lin = new JsonObject();
                    lin.addProperty("type", "minecraft:linear");
                    lin.addProperty("base", c + m);
                    lin.addProperty("per_level_above_first", m);
                    n.add("enchanted_chance", lin);
                    replaceContents(o, n);
                    ctx.changed = true;
                }
            }
            default -> {
            }
        }
    }

    private static void lootFunction(JsonObject o, String fn, Ctx ctx) {
        switch (fn) {
            case "minecraft:copy_nbt" -> {
                o.addProperty("function", "minecraft:copy_custom_data");
                ctx.changed = true;
            }
            case "minecraft:set_nbt" -> {
                o.addProperty("function", "minecraft:set_custom_data");
                ctx.changed = true;
            }
            case "minecraft:looting_enchant" -> {
                o.addProperty("function", "minecraft:enchanted_count_increase");
                if (!o.has("enchantment")) {
                    o.addProperty("enchantment", "minecraft:looting");
                }
                ctx.changed = true;
            }
            case "minecraft:enchant_randomly" -> {
                if (o.has("enchantments") && !o.has("options")) {
                    renameKey(o, "enchantments", "options");
                    ctx.changed = true;
                }
            }
            case "minecraft:enchant_with_levels" -> {
                if (o.has("treasure")) {
                    boolean t = o.get("treasure").getAsBoolean();
                    o.remove("treasure");
                    o.addProperty("options", t ? "#minecraft:on_random_loot" : "#minecraft:in_enchanting_table");
                    ctx.changed = true;
                    ctx.issue(Severity.WARNING, "enchant_with_levels treasure flag approximated with an enchantment tag");
                }
            }
            case "minecraft:set_attributes" -> {
                JsonArray mods = Json.array(o, "modifiers");
                if (mods != null) {
                    for (JsonElement me : mods) {
                        if (!me.isJsonObject()) {
                            continue;
                        }
                        JsonObject m = me.getAsJsonObject();
                        if (m.has("name") || (m.has("id") && Json.isString(m.get("id")) && m.get("id").getAsString().contains("-"))) {
                            String name = Json.str(m, "name");
                            String id = "bridge:" + (name == null ? "modifier" : name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_"));
                            m.remove("name");
                            m.addProperty("id", id);
                            ctx.changed = true;
                            ctx.issue(Severity.WARNING, "set_attributes modifier UUID/name replaced by synthetic id " + id);
                        }
                    }
                }
            }
            default -> {
            }
        }
        JsonObject fluid = Json.obj(o, "fluid");
        if (fluid != null && fluid.has("fluid") && !fluid.has("id")) {
            renameKey(fluid, "fluid", "id");
            ctx.changed = true;
            if (fluid.has("nbt") || fluid.has("tag")) {
                ctx.issue(Severity.UNTRANSLATABLE, "fluid stack NBT in a loot function (1.21 uses data components)");
            }
        }
    }

    /** Vanilla 1.20.1 item predicate to the 1.20.5+ form with sub predicates. */
    private static void itemPredicate(JsonObject p, Ctx ctx) {
        JsonObject preds = Json.obj(p, "predicates");
        boolean had = preds != null;
        if (preds == null) {
            preds = new JsonObject();
        }
        if (Json.isString(p.get("tag")) && !p.has("items")) {
            String t = p.remove("tag").getAsString();
            String mt = ForgeTags.map(t);
            if (!mt.equals(t)) {
                ctx.forgeTagRefs++;
            }
            p.addProperty("items", "#" + mt);
            ctx.changed = true;
        }
        if (Json.isString(p.get("item")) && !p.has("items")) {
            p.add("items", p.remove("item"));
            ctx.changed = true;
        }
        JsonElement nbt = p.remove("nbt");
        if (nbt != null) {
            preds.add("minecraft:custom_data", nbt);
            ctx.changed = true;
            ctx.issue(Severity.WARNING, "item predicate NBT moved to minecraft:custom_data (other components are not matched)");
        }
        for (String[] k : new String[][]{{"enchantments", "minecraft:enchantments"}, {"stored_enchantments", "minecraft:stored_enchantments"}}) {
            JsonArray ench = Json.array(p, k[0]);
            if (ench != null) {
                p.remove(k[0]);
                for (JsonElement x : ench) {
                    if (x.isJsonObject()) {
                        renameKey(x.getAsJsonObject(), "enchantment", "enchantments");
                    }
                }
                preds.add(k[1], ench);
                ctx.changed = true;
            }
        }
        if (Json.isString(p.get("potion"))) {
            preds.add("minecraft:potion_contents", p.remove("potion"));
            ctx.changed = true;
        }
        if (p.has("durability")) {
            JsonObject dmg = new JsonObject();
            dmg.add("durability", p.remove("durability"));
            preds.add("minecraft:damage", dmg);
            ctx.changed = true;
        }
        String type = Json.str(p, "type");
        if (type != null) {
            if (type.equals("tconstruct:tool_stack")) {
                p.remove("type");
                JsonObject ts = new JsonObject();
                if (p.has("predicate")) {
                    ts.add("predicate", p.remove("predicate"));
                }
                preds.add("tconstruct:tool_stack", ts);
                ctx.changed = true;
            } else {
                ctx.issue(Severity.UNTRANSLATABLE, "custom item predicate type " + type + " has no known 1.21 form");
            }
        }
        if (!had && !preds.isEmpty()) {
            p.add("predicates", preds);
        }
    }

    // ---------------------------------------------------------------- strings

    /** String values in arrays (tag values, item lists). */
    /** Mods whose namespace changed for Minecraft 1.21.1 (their content kept its paths) */
    private static final Map<String, String> NAMESPACE_RENAMES = Map.of("attributeslib:", "apothic_attributes:");

    private static String renamedNamespace(String s) {
        for (Map.Entry<String, String> e : NAMESPACE_RENAMES.entrySet()) {
            if (s.startsWith(e.getKey())) {
                return e.getValue() + s.substring(e.getKey().length());
            }
            if (s.startsWith("#" + e.getKey())) {
                return "#" + e.getValue() + s.substring(e.getKey().length() + 1);
            }
        }
        return null;
    }

    private static String mapString(String s, String parentKey, Ctx ctx) {
        String ns = renamedNamespace(s);
        if (ns != null) {
            ctx.changed = true;
            return ns;
        }
        if (s.startsWith("#forge:")) {
            ctx.forgeTagRefs++;
            ctx.changed = true;
            return "#" + ForgeTags.map(s.substring(1));
        }
        String id = ID_RENAMES.get(s);
        if (id != null) {
            ctx.changed = true;
            return id;
        }
        if (s.startsWith("#") && TAG_RENAMES.containsKey(s.substring(1))) {
            ctx.changed = true;
            return "#" + TAG_RENAMES.get(s.substring(1));
        }
        return null;
    }

    /** String values under a key. */
    private static String mapKeyedString(String key, String s, Ctx ctx) {
        String ns = renamedNamespace(s);
        if (ns != null) {
            return ns;
        }
        if (s.startsWith("#forge:")) {
            ctx.forgeTagRefs++;
            return "#" + ForgeTags.map(s.substring(1));
        }
        if (s.startsWith("forge:") && ID_RENAMES.containsKey(s)) {
            return ID_RENAMES.get(s);
        }
        if (s.startsWith("forge:") && (key.toLowerCase(java.util.Locale.ROOT).contains("tag") || key.equals("match"))) {
            ctx.forgeTagRefs++;
            return ForgeTags.map(s);
        }
        if (ctx.category == Category.MODEL && key.equals("parent") && s.startsWith("forge:")) {
            return "neoforge:" + s.substring(6);
        }
        if (key.equals("attribute") && ATTRIBUTE_RENAMES.containsKey(s)) {
            return ATTRIBUTE_RENAMES.get(s);
        }
        if (key.equals("rarity") && RARITY_RENAMES.containsKey(s)) {
            return RARITY_RENAMES.get(s);
        }
        if (key.toLowerCase(java.util.Locale.ROOT).contains("tag") && TAG_RENAMES.containsKey(s)) {
            return TAG_RENAMES.get(s);
        }
        String id = ID_RENAMES.get(s);
        if (id != null && (key.equals("item") || key.equals("id") || key.equals("block") || key.equals("name") || key.equals("result")
                || key.equals("leftover"))) {
            return id;
        }
        return null;
    }

    /** Reports Forge ids the rules did not handle. */
    private static void leftovers(JsonElement e, Ctx ctx) {
        if (e.isJsonObject()) {
            for (Map.Entry<String, JsonElement> m : e.getAsJsonObject().entrySet()) {
                if (m.getKey().startsWith("forge:")) {
                    ctx.issue(Severity.UNTRANSLATABLE, "Forge key '" + m.getKey() + "' left");
                }
                JsonElement v = m.getValue();
                if (Json.isString(v) && TYPE_UNTRANSLATABLE.containsKey(v.getAsString())) {
                    continue;
                }
                if (Json.isString(v) && (m.getKey().equals("type") || m.getKey().equals("condition") || m.getKey().equals("function"))
                        && v.getAsString().startsWith("forge:")) {
                    ctx.issue(Severity.UNTRANSLATABLE, "unknown Forge " + m.getKey() + " '" + v.getAsString() + "'");
                } else if (Json.isString(v) && v.getAsString().startsWith("forge:")) {
                    ctx.issue(Severity.WARNING, "Forge id '" + v.getAsString() + "' under '" + m.getKey() + "' left unchanged");
                } else {
                    leftovers(v, ctx);
                }
            }
        } else if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) {
                leftovers(x, ctx);
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    /** Renames a key keeping its position. */
    static void renameKey(JsonObject o, String from, String to) {
        if (!o.has(from) || o.has(to)) {
            return;
        }
        List<Map.Entry<String, JsonElement>> es = new ArrayList<>(o.entrySet());
        for (Map.Entry<String, JsonElement> x : es) {
            o.remove(x.getKey());
        }
        for (Map.Entry<String, JsonElement> x : es) {
            o.add(x.getKey().equals(from) ? to : x.getKey(), x.getValue());
        }
    }

    private static void replaceContents(JsonObject target, JsonObject source) {
        for (String k : new ArrayList<>(target.keySet())) {
            target.remove(k);
        }
        for (Map.Entry<String, JsonElement> e : source.entrySet()) {
            target.add(e.getKey(), e.getValue());
        }
    }
}
