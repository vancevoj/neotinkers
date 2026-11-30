package neotinkers.bridge.translator.data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Forge 1.20.1 {@code forge:} tag ids to their NeoForge 1.21.1 equivalents. Most paths carry over unchanged into
 * the {@code c:} namespace (metals, gems, dusts, ores, storage blocks, Tinkers' molten fluids); the exceptions
 * below are the renames from the NeoForge 20.5 tag overhaul plus the ones observed in the official 1.20.1 vs
 * Neo Tinkers' data diff (cobblestone to cobblestones, glass to glass_blocks, tools/bows to tools/bow, heads to
 * minecraft:skulls, ...). Tag type (item, block, fluid) does not change the mapping.
 */
public final class ForgeTags {
    private static final Map<String, String> EXACT = new LinkedHashMap<>();
    private static final Map<String, String> PREFIX = new LinkedHashMap<>();

    static {
        exact("cobblestone", "c:cobblestones");
        exact("stone", "c:stones");
        exact("sand", "c:sands");
        exact("gravel", "c:gravels");
        exact("glass", "c:glass_blocks");
        exact("glass/colorless", "c:glass_blocks/colorless");
        exact("glass/tinted", "c:glass_blocks/tinted");
        exact("glass/silica", "c:glass_blocks/cheap");
        exact("stained_glass", "c:glass_blocks");
        exact("stained_glass_panes", "c:glass_panes");
        exact("obsidian", "c:obsidians");
        exact("netherrack", "c:netherracks");
        exact("sandstone", "c:sandstone/blocks");
        exact("gunpowder", "c:gunpowders");
        exact("leather", "c:leathers");
        exact("string", "c:strings");
        exact("slimeballs", "c:slime_balls");
        exact("heads", "minecraft:skulls");
        exact("shears", "c:tools/shear");
        exact("dusts/prismarine", "c:gems/prismarine");
        exact("tools/bows", "c:tools/bow");
        exact("tools/knives", "c:tools/knife");
        exact("tools/crossbows", "c:tools/crossbow");
        exact("tools/fishing_rods", "c:tools/fishing_rod");
        exact("tools/shields", "c:tools/shield");
        exact("tools/tridents", "c:tools/spear");
        exact("tools/swords", "minecraft:swords");
        exact("tools/axes", "minecraft:axes");
        exact("tools/pickaxes", "minecraft:pickaxes");
        exact("tools/shovels", "minecraft:shovels");
        exact("tools/hoes", "minecraft:hoes");
        exact("armors/helmets", "minecraft:head_armor");
        exact("armors/chestplates", "minecraft:chest_armor");
        exact("armors/leggings", "minecraft:leg_armor");
        exact("armors/boots", "minecraft:foot_armor");
        exact("lava", "minecraft:lava");
        exact("water", "minecraft:water");
        // biome tags NeoForge renamed for 1.21.1
        exact("is_coniferous", "c:is_coniferous_tree");
        exact("is_sparse", "c:is_sparse_vegetation");
        exact("is_dense", "c:is_dense_vegetation");
        exact("is_water", "c:is_aquatic");
        exact("is_peak", "c:is_mountain_peak");
        exact("is_slope", "c:is_mountain_slope");
        prefix("cobblestone/", "c:cobblestones/");
        prefix("sand/", "c:sands/");
        prefix("glass/", "c:dyed/");
        prefix("glass_panes/", "c:glass_panes/");
    }

    private ForgeTags() {
    }

    private static void exact(String forgePath, String target) {
        EXACT.put(forgePath, target);
    }

    private static void prefix(String forgePrefix, String targetPrefix) {
        PREFIX.put(forgePrefix, targetPrefix);
    }

    /** Maps a full tag id; non {@code forge:} ids are returned unchanged. */
    public static String map(String id) {
        if (id == null || !id.startsWith("forge:")) {
            return id;
        }
        String path = id.substring("forge:".length());
        String e = EXACT.get(path);
        if (e != null) {
            return e;
        }
        for (Map.Entry<String, String> p : PREFIX.entrySet()) {
            if (path.startsWith(p.getKey())) {
                return p.getValue() + path.substring(p.getKey().length());
            }
        }
        return "c:" + path;
    }

    /** True when the mapping is not the plain {@code forge:x -> c:x} default. */
    public static boolean isRenamed(String id) {
        String m = map(id);
        return m != null && id != null && id.startsWith("forge:") && !m.equals("c:" + id.substring(6));
    }
}
