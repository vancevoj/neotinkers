package neotinkers.bridge.testmods.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import slimeknights.tconstruct.library.materials.MaterialRegistry;
import slimeknights.tconstruct.library.materials.definition.IMaterial;
import slimeknights.tconstruct.library.materials.stats.IMaterialStats;
import slimeknights.tconstruct.library.modifiers.Modifier;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.definition.ToolDefinition;
import slimeknights.tconstruct.library.tools.definition.ToolDefinitionLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Test-only probe for the P2 gate. On server start it writes sorted, path free dumps of everything content
 * related (registries, tags, recipes with a hash of their serialized form, loot tables with hashes, every data
 * resource with its pack and hash, and Tinkers' own datapack registries), then stops the server.
 * Output dir: -Dntprobe.out (default probe-dump). -Dntprobe.halt=false keeps the server running.
 */
@Mod("ntprobe")
public final class ProbeMod {
    public ProbeMod(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, this::started);
    }

    private void started(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        Path out = Path.of(System.getProperty("ntprobe.out", "probe-dump"));
        try {
            Files.createDirectories(out);
            write(out.resolve("registries.txt"), registries(server));
            write(out.resolve("tags.txt"), tags(server));
            write(out.resolve("recipes.txt"), recipes(server));
            write(out.resolve("loot_tables.txt"), lootTables(server));
            write(out.resolve("resources.txt"), resources(server));
            write(out.resolve("tinkers.txt"), tinkers());
            write(out.resolve("packs.txt"), new ArrayList<>(server.getPackRepository().getSelectedIds()));
            write(out.resolve("mods.txt"), mods());
            Files.writeString(out.resolve("DONE"), "ok\n");
        } catch (Throwable t) {
            try {
                Files.writeString(out.resolve("FAILED"), String.valueOf(t));
            } catch (IOException ignored) {
                // nothing more to do
            }
        }
        if (!"false".equals(System.getProperty("ntprobe.halt"))) {
            server.halt(false);
        }
    }

    private static List<String> registries(MinecraftServer server) {
        List<String> lines = new ArrayList<>();
        server.registryAccess().registries().forEach(e -> {
            String reg = e.key().location().toString();
            for (ResourceLocation id : e.value().keySet()) {
                lines.add(reg + "\t" + id);
            }
        });
        return lines;
    }

    private static List<String> tags(MinecraftServer server) {
        List<String> lines = new ArrayList<>();
        server.registryAccess().registries().forEach(e -> tagsOf(e, lines));
        return lines;
    }

    private static <T> void tagsOf(RegistryAccess.RegistryEntry<T> e, List<String> lines) {
        String reg = e.key().location().toString();
        Registry<T> registry = e.value();
        registry.getTags().forEach(pair -> {
            HolderSet.Named<T> set = pair.getSecond();
            List<String> ids = new ArrayList<>();
            for (Holder<T> h : set) {
                ids.add(h.unwrapKey().map(k -> k.location().toString()).orElse("<direct>"));
            }
            ids.sort(String::compareTo);
            lines.add(reg + "\t#" + pair.getFirst().location() + "\t" + String.join(",", ids));
        });
    }

    private static List<String> recipes(MinecraftServer server) {
        DynamicOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        List<String> lines = new ArrayList<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            Recipe<?> r = holder.value();
            String type = String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(r.getType()));
            String hash;
            try {
                hash = hash(canonical(Recipe.CODEC.encodeStart(ops, r).getOrThrow()));
            } catch (Throwable t) {
                hash = "ENCODE_FAILED " + t.getClass().getSimpleName();
            }
            lines.add(holder.id() + "\t" + type + "\t" + hash);
        }
        return lines;
    }

    private static List<String> lootTables(MinecraftServer server) {
        DynamicOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        List<String> lines = new ArrayList<>();
        for (ResourceLocation id : server.reloadableRegistries().getKeys(Registries.LOOT_TABLE)) {
            String hash;
            try {
                LootTable table = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
                hash = hash(canonical(LootTable.DIRECT_CODEC.encodeStart(ops, table).getOrThrow()));
            } catch (Throwable t) {
                hash = "ENCODE_FAILED " + t.getClass().getSimpleName();
            }
            lines.add(id + "\t" + hash);
        }
        return lines;
    }

    /** Vanilla data folders plus every data/<namespace>/<folder> found in the loaded mod files. */
    private static java.util.Set<String> dataFolders() {
        java.util.Set<String> folders = new java.util.TreeSet<>(List.of("advancement", "recipe", "loot_table", "tags", "worldgen",
                "dimension", "dimension_type", "damage_type", "enchantment", "enchantment_provider", "function", "structure",
                "predicate", "item_modifier", "chat_type", "trim_material", "trim_pattern", "banner_pattern", "painting_variant",
                "wolf_variant", "jukebox_song", "datapacks"));
        for (var info : ModList.get().getModFiles()) {
            Path data = info.getFile().findResource("data");
            if (!Files.isDirectory(data)) {
                continue;
            }
            try (var namespaces = Files.list(data)) {
                for (Path ns : namespaces.toList()) {
                    if (Files.isDirectory(ns)) {
                        try (var dirs = Files.list(ns)) {
                            dirs.filter(Files::isDirectory).forEach(d -> folders.add(d.getFileName().toString().replace("/", "")));
                        }
                    }
                }
            } catch (IOException ignored) {
                // a mod file that cannot be listed simply contributes no folder names
            }
        }
        return folders;
    }

    private static List<String> resources(MinecraftServer server) {
        List<String> lines = new ArrayList<>();
        Map<ResourceLocation, List<Resource>> stacks = new TreeMap<>();
        for (String folder : dataFolders()) {
            stacks.putAll(server.getResourceManager().listResourceStacks(folder, id -> true));
        }
        for (Map.Entry<ResourceLocation, List<Resource>> e : stacks.entrySet()) {
            for (Resource res : e.getValue()) {
                String h;
                try (InputStream in = res.open()) {
                    h = hash(in.readAllBytes());
                } catch (IOException ex) {
                    h = "READ_FAILED";
                }
                lines.add(e.getKey() + "\t" + res.sourcePackId() + "\t" + h);
            }
        }
        return lines;
    }

    private static List<String> tinkers() {
        List<String> lines = new ArrayList<>();
        for (IMaterial m : MaterialRegistry.getInstance().getAllMaterials()) {
            List<String> stats = new ArrayList<>();
            for (IMaterialStats s : MaterialRegistry.getInstance().getAllStats(m.getIdentifier())) {
                stats.add(String.valueOf(s.getIdentifier()));
            }
            stats.sort(String::compareTo);
            List<String> traits = new ArrayList<>();
            for (ModifierEntry t : MaterialRegistry.getInstance().getDefaultTraits(m.getIdentifier())) {
                traits.add(t.getId() + "@" + t.getLevel());
            }
            lines.add("material\t" + m.getIdentifier() + "\ttier=" + m.getTier() + " craftable=" + m.isCraftable() + " hidden=" + m.isHidden()
                    + " stats=" + stats + " traits=" + traits);
        }
        ModifierManager.INSTANCE.getAllValues().map(Modifier::getId).map(String::valueOf).forEach(id -> lines.add("modifier\t" + id));
        for (ToolDefinition d : ToolDefinitionLoader.getInstance().getRegisteredToolDefinitions()) {
            lines.add("tool_definition\t" + d.getId() + "\tloaded=" + d.isDataLoaded());
        }
        return lines;
    }

    private static List<String> mods() {
        List<String> lines = new ArrayList<>();
        ModList.get().getMods().forEach(m -> lines.add(m.getModId() + "\t" + m.getVersion() + "\t" + m.getDisplayName()));
        return lines;
    }

    /** JSON with object keys sorted recursively, so hashes do not depend on map iteration order. */
    private static byte[] canonical(JsonElement e) {
        return sort(e).toString().getBytes(StandardCharsets.UTF_8);
    }

    private static JsonElement sort(JsonElement e) {
        if (e.isJsonObject()) {
            TreeMap<String, JsonElement> m = new TreeMap<>();
            for (Map.Entry<String, JsonElement> x : e.getAsJsonObject().entrySet()) {
                m.put(x.getKey(), sort(x.getValue()));
            }
            JsonObject o = new JsonObject();
            m.forEach(o::add);
            return o;
        }
        if (e.isJsonArray()) {
            JsonArray a = new JsonArray();
            for (JsonElement x : e.getAsJsonArray()) {
                a.add(sort(x));
            }
            return a;
        }
        return e;
    }

    private static String hash(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)).substring(0, 20);
        } catch (Exception e) {
            return "NOHASH";
        }
    }

    private static void write(Path file, List<String> lines) throws IOException {
        List<String> sorted = new ArrayList<>(lines);
        sorted.sort(Comparator.naturalOrder());
        Files.write(file, sorted, StandardCharsets.UTF_8);
    }
}
