package neotinkers.bridge.translator.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.util.Json;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rule based rewrite of an addon's {@code data/} (and the few {@code assets/} model loader ids) from the
 * Forge 1.20.1 layout and formats to NeoForge 1.21.1. Rules were derived from the official Tinkers 1.20.1
 * data versus the Neo Tinkers' 1.21.1 data (git upstream/1.20.1 against 1.21.1-dev) and from the vanilla
 * 1.20.5 format changes. Every file that cannot be translated safely is reported, never silently dropped.
 */
public final class DataTranslator {

    /** How bad a data issue is. Only UNTRANSLATABLE means the file will not work as intended. */
    public enum Severity { UNTRANSLATABLE, WARNING, INFO }

    public record Issue(String path, Severity severity, String message) {
    }

    public record Stats(int dataFiles, int assetFiles, int jsonFiles, int pathRenamed, int jsonRewritten,
                        int untranslatableFiles, int mergedTags, int forgeTagRefs) {
    }

    /**
     * @param files       translated resources keyed by their new path (unchanged files included)
     * @param pathChanges old path to new path for every renamed file
     */
    public record Result(Map<String, byte[]> files, Map<String, String> pathChanges, List<Issue> issues, Stats stats) {
        public List<Issue> untranslatable() {
            List<Issue> out = new ArrayList<>();
            for (Issue i : issues) {
                if (i.severity() == Severity.UNTRANSLATABLE) {
                    out.add(i);
                }
            }
            return out;
        }
    }

    /** 1.20.x plural datapack folders and their 1.21 singular names (relative to {@code data/<ns>/}). */
    static final Map<String, String> FOLDER_RENAMES = new LinkedHashMap<>();

    static {
        FOLDER_RENAMES.put("recipes/", "recipe/");
        FOLDER_RENAMES.put("loot_tables/", "loot_table/");
        FOLDER_RENAMES.put("advancements/", "advancement/");
        FOLDER_RENAMES.put("functions/", "function/");
        FOLDER_RENAMES.put("structures/", "structure/");
        FOLDER_RENAMES.put("predicates/", "predicate/");
        FOLDER_RENAMES.put("item_modifiers/", "item_modifier/");
        FOLDER_RENAMES.put("tags/items/", "tags/item/");
        FOLDER_RENAMES.put("tags/blocks/", "tags/block/");
        FOLDER_RENAMES.put("tags/fluids/", "tags/fluid/");
        FOLDER_RENAMES.put("tags/entity_types/", "tags/entity_type/");
        FOLDER_RENAMES.put("tags/game_events/", "tags/game_event/");
        FOLDER_RENAMES.put("tags/functions/", "tags/function/");
        FOLDER_RENAMES.put("forge/biome_modifier/", "neoforge/biome_modifier/");
        FOLDER_RENAMES.put("forge/structure_modifier/", "neoforge/structure_modifier/");
    }

    public Result translate(JarModel jar) {
        Map<String, byte[]> res = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> e : jar.entries().entrySet()) {
            if (e.getKey().startsWith("data/") || e.getKey().startsWith("assets/")) {
                res.put(e.getKey(), e.getValue());
            }
        }
        return translate(res);
    }

    /** Translates a set of resources ({@code data/...} and {@code assets/...} paths). */
    public Result translate(Map<String, byte[]> resources) {
        Map<String, byte[]> out = new LinkedHashMap<>();
        Map<String, String> pathChanges = new LinkedHashMap<>();
        List<Issue> issues = new ArrayList<>();
        Map<String, List<JsonObject>> tagMerges = new LinkedHashMap<>();
        int data = 0, assets = 0, json = 0, renamed = 0, rewritten = 0, forgeTagRefs = 0;
        Set<String> untranslatable = new LinkedHashSet<>();

        for (Map.Entry<String, byte[]> e : resources.entrySet()) {
            String path = e.getKey();
            boolean isData = path.startsWith("data/");
            if (isData) {
                data++;
            } else if (path.startsWith("assets/")) {
                assets++;
            } else {
                out.put(path, e.getValue());
                continue;
            }
            String newPath = isData ? mapDataPath(path) : path;
            if (!newPath.equals(path)) {
                renamed++;
                pathChanges.put(path, newPath);
            }
            byte[] bytes = e.getValue();
            if (path.endsWith(".json") || path.endsWith(".mcmeta")) {
                if (!isData && !path.contains("/models/")) {
                    String textures = JsonRules.renameTextures(new String(bytes, StandardCharsets.UTF_8));
                    if (textures != null) {
                        rewritten++;
                        bytes = textures.getBytes(StandardCharsets.UTF_8);
                    }
                    putChecked(out, newPath, bytes, path, issues);
                    continue;
                }
                json++;
                JsonElement parsed = Json.parseLenient(bytes).orElse(null);
                if (parsed == null) {
                    issues.add(new Issue(path, Severity.UNTRANSLATABLE, "not valid JSON, copied unchanged"));
                    untranslatable.add(path);
                    putChecked(out, newPath, bytes, path, issues);
                    continue;
                }
                JsonRules.Category cat = isData ? category(newPath) : JsonRules.Category.MODEL;
                if (cat == JsonRules.Category.RECIPE && parsed.isJsonObject()) {
                    List<JsonObject> alts = conditionalAlternatives(parsed.getAsJsonObject());
                    if (alts.size() > 1) {
                        issues.add(new Issue(path, Severity.WARNING, "forge:conditional with " + alts.size()
                                + " alternatives split into " + alts.size() + " recipes guarded by exclusive conditions (alternatives 2+ get new ids)"));
                        for (int k = 0; k < alts.size(); k++) {
                            String p2 = k == 0 ? newPath : newPath.substring(0, newPath.length() - 5) + "_bridge_alt" + (k + 1) + ".json";
                            JsonRules.Ctx c2 = new JsonRules.Ctx(path, p2, cat);
                            JsonElement r2 = JsonRules.apply(alts.get(k), c2);
                            forgeTagRefs += c2.forgeTagRefs;
                            for (Issue i : c2.issues) {
                                issues.add(i);
                                if (i.severity() == Severity.UNTRANSLATABLE) {
                                    untranslatable.add(path);
                                }
                            }
                            putChecked(out, p2, Json.pretty(r2).getBytes(StandardCharsets.UTF_8), path, issues);
                        }
                        rewritten++;
                        continue;
                    }
                }
                JsonRules.Ctx ctx = new JsonRules.Ctx(path, newPath, cat);
                JsonElement result = JsonRules.apply(parsed, ctx);
                forgeTagRefs += ctx.forgeTagRefs;
                for (Issue i : ctx.issues) {
                    issues.add(i);
                    if (i.severity() == Severity.UNTRANSLATABLE) {
                        untranslatable.add(path);
                    }
                }
                if (ctx.category == JsonRules.Category.TAG && result.isJsonObject() && out.containsKey(newPath)) {
                    tagMerges.computeIfAbsent(newPath, k -> new ArrayList<>()).add(result.getAsJsonObject());
                    continue;
                }
                if (ctx.changed) {
                    rewritten++;
                    bytes = Json.pretty(result).getBytes(StandardCharsets.UTF_8);
                }
                putChecked(out, newPath, bytes, path, issues);
            } else if (!isData && path.contains("/shaders/") && (path.endsWith(".vsh") || path.endsWith(".fsh") || path.endsWith(".glsl"))) {
                byte[] shader = Shaders.translate(bytes);
                if (shader != bytes) {
                    rewritten++;
                    issues.add(new Issue(path, Severity.INFO, "1.20.1 shader calls adapted to 1.21.1's shader includes"));
                }
                putChecked(out, newPath, shader, path, issues);
            } else {
                putChecked(out, newPath, bytes, path, issues);
            }
        }
        int merged = 0;
        for (Map.Entry<String, List<JsonObject>> m : tagMerges.entrySet()) {
            JsonObject base = Json.parseObject(out.get(m.getKey())).orElse(new JsonObject());
            JsonArray values = Json.array(base, "values");
            if (values == null) {
                values = new JsonArray();
                base.add("values", values);
            }
            for (JsonObject extra : m.getValue()) {
                JsonArray ev = Json.array(extra, "values");
                if (ev != null) {
                    for (JsonElement v : ev) {
                        if (!values.contains(v)) {
                            values.add(v);
                        }
                    }
                }
                merged++;
            }
            out.put(m.getKey(), Json.pretty(base).getBytes(StandardCharsets.UTF_8));
            issues.add(new Issue(m.getKey(), Severity.INFO, "merged " + m.getValue().size() + " forge tag file(s) into this c tag"));
        }
        return new Result(out, pathChanges, Collections.unmodifiableList(issues),
                new Stats(data, assets, json, renamed, rewritten, untranslatable.size(), merged, forgeTagRefs));
    }

    /**
     * Expands a Forge {@code forge:conditional} recipe with several alternatives ("first match wins") into one
     * recipe per alternative, each guarded by its own conditions plus the negation of every earlier alternative's.
     * Returns an empty list for anything else (single alternative recipes are flattened by {@link JsonRules}).
     */
    static List<JsonObject> conditionalAlternatives(JsonObject o) {
        List<JsonObject> out = new ArrayList<>();
        if (!"forge:conditional".equals(Json.str(o, "type"))) {
            return out;
        }
        JsonArray recipes = Json.array(o, "recipes");
        if (recipes == null || recipes.size() < 2) {
            return out;
        }
        List<JsonArray> previous = new ArrayList<>();
        // conditions next to the alternatives apply to every one of them
        JsonArray root = Json.array(o, "conditions");
        for (JsonElement e : recipes) {
            JsonObject alt = e.isJsonObject() ? e.getAsJsonObject() : null;
            JsonObject recipe = Json.obj(alt, "recipe");
            if (recipe == null) {
                return new ArrayList<>();
            }
            JsonArray own = Json.array(alt, "conditions");
            JsonArray conds = new JsonArray();
            if (root != null) {
                conds.addAll(root.deepCopy());
            }
            if (own != null) {
                conds.addAll(own.deepCopy());
            }
            for (JsonArray prev : previous) {
                JsonObject not = new JsonObject();
                not.addProperty("type", "forge:not");
                if (prev.size() == 1) {
                    not.add("value", prev.get(0).deepCopy());
                } else {
                    JsonObject and = new JsonObject();
                    and.addProperty("type", "forge:and");
                    and.add("values", prev.deepCopy());
                    not.add("value", and);
                }
                conds.add(not);
            }
            previous.add(own == null ? new JsonArray() : own);
            JsonObject r = new JsonObject();
            if (!conds.isEmpty()) {
                r.add("conditions", conds);
            }
            for (java.util.Map.Entry<String, JsonElement> x : recipe.deepCopy().entrySet()) {
                if (!x.getKey().equals("conditions")) {
                    r.add(x.getKey(), x.getValue());
                }
            }
            out.add(r);
            // an alternative without real conditions always wins: the ones after it never load on Forge
            if (own == null || own.asList().stream().allMatch(c -> c.isJsonObject()
                    && ("forge:true".equals(Json.str(c.getAsJsonObject(), "type")) || "neoforge:true".equals(Json.str(c.getAsJsonObject(), "type"))))) {
                break;
            }
        }
        if (out.size() < 2) {
            // one reachable alternative: flattened like a single one, with the conditions next to it
            return new ArrayList<>();
        }
        return out;
    }

    private static void putChecked(Map<String, byte[]> out, String newPath, byte[] bytes, String oldPath, List<Issue> issues) {
        if (out.containsKey(newPath)) {
            issues.add(new Issue(oldPath, Severity.WARNING, "renamed path " + newPath + " collides with another file, kept the first"));
            return;
        }
        out.put(newPath, bytes);
    }

    /** New location of a {@code data/} path. */
    public static String mapDataPath(String path) {
        String[] p = path.split("/", 3);
        if (p.length < 3) {
            return path;
        }
        String ns = p[1];
        String rest = p[2];
        for (Map.Entry<String, String> r : FOLDER_RENAMES.entrySet()) {
            if (rest.startsWith(r.getKey())) {
                rest = r.getValue() + rest.substring(r.getKey().length());
                break;
            }
        }
        if (ns.equals("forge")) {
            if (rest.startsWith("tags/")) {
                String[] t = rest.split("/", 3);
                if (t.length == 3 && t[2].endsWith(".json")) {
                    String tagPath = t[2].substring(0, t[2].length() - 5);
                    String mapped = ForgeTags.map("forge:" + tagPath);
                    int colon = mapped.indexOf(':');
                    return "data/" + mapped.substring(0, colon) + "/tags/" + t[1] + "/" + mapped.substring(colon + 1) + ".json";
                }
                return "data/c/" + rest;
            }
            if (rest.startsWith("loot_modifiers/")) {
                return "data/neoforge/" + rest;
            }
        }
        return "data/" + ns + "/" + rest;
    }

    static JsonRules.Category category(String newPath) {
        String[] p = newPath.split("/", 4);
        if (p.length < 4) {
            return JsonRules.Category.GENERIC;
        }
        String top = p[2];
        return switch (top) {
            case "recipe" -> JsonRules.Category.RECIPE;
            case "tags" -> JsonRules.Category.TAG;
            case "loot_table" -> JsonRules.Category.LOOT_TABLE;
            case "advancement" -> JsonRules.Category.ADVANCEMENT;
            case "tinkering" -> JsonRules.Category.TINKERING;
            case "loot_modifiers" -> JsonRules.Category.LOOT_MODIFIER;
            case "item_modifier" -> JsonRules.Category.LOOT_FUNCTION;
            case "predicate" -> JsonRules.Category.LOOT_CONDITION;
            case "mantle" -> JsonRules.Category.MANTLE;
            case "neoforge" -> JsonRules.Category.NEOFORGE;
            case "worldgen" -> JsonRules.Category.WORLDGEN;
            default -> JsonRules.Category.GENERIC;
        };
    }

    static JsonPrimitive s(String v) {
        return new JsonPrimitive(v);
    }
}
