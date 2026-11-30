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
            write(out.resolve("legacy-tool-tag.txt"), legacyToolTag(server));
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

    /**
     * A 1.20.1 addon writing to a Tinkers tool's item tag through the bridge (getOrCreateTag().put..., and a nested
     * write into tic_persistent, as on Forge): the write lands in Neo Tinkers' tool data, a copy taken before stays as it
     * was, Neo Tinkers' own tool writes keep it, and it survives saving, loading and the network codec. Reached by
     * reflection (the bridge runtime and Neo Tinkers' tool data are not compile dependencies of the probe).
     */
    private static List<String> legacyToolTag(MinecraftServer server) {
        List<String> lines = new ArrayList<>();
        try {
            ClassLoader cl = ProbeMod.class.getClassLoader();
            Class<?> legacy = Class.forName("neotinkers.legacy.mc.LegacyItemStack", true, cl);
            java.lang.reflect.Method getOrCreateTag = legacy.getMethod("getOrCreateTag", net.minecraft.world.item.ItemStack.class);
            java.lang.reflect.Method getTag = legacy.getMethod("getTag", net.minecraft.world.item.ItemStack.class);
            Class<?> toolData = Class.forName("slimeknights.tconstruct.library.tools.nbt.ToolDataComponents", true, cl);
            java.lang.reflect.Method dataOf = toolData.getMethod("getTag", net.minecraft.world.item.ItemStack.class);
            Class<?> toolStack = Class.forName("slimeknights.tconstruct.library.tools.nbt.ToolStack", true, cl);
            java.lang.reflect.Method from = toolStack.getMethod("from", net.minecraft.world.item.ItemStack.class);
            java.lang.reflect.Method setDamage = toolStack.getMethod("setDamage", int.class);

            net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(
                    BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("tconstruct", "pickaxe")));
            from.invoke(null, stack); // gives the tool its tool data, as any Tinkers code touching it does
            net.minecraft.world.item.ItemStack before = stack.copy();

            net.minecraft.nbt.CompoundTag tag = (net.minecraft.nbt.CompoundTag) getOrCreateTag.invoke(null, stack);
            tag.putString("probe_key", "written");
            net.minecraft.nbt.CompoundTag persistent = tag.getCompound("tic_persistent");
            persistent.putInt("probe_level", 3);
            tag.put("tic_persistent", persistent);

            net.minecraft.nbt.CompoundTag data = (net.minecraft.nbt.CompoundTag) dataOf.invoke(null, stack);
            check(lines, "write lands in tool data", data != null && "written".equals(data.getString("probe_key"))
                    && data.getCompound("tic_persistent").getInt("probe_level") == 3);
            net.minecraft.nbt.CompoundTag beforeData = (net.minecraft.nbt.CompoundTag) dataOf.invoke(null, before);
            check(lines, "copy taken before is unchanged", beforeData == null || !beforeData.contains("probe_key"));
            check(lines, "stack differs from the copy (slot sync sees it)", !net.minecraft.world.item.ItemStack.isSameItemSameComponents(before, stack));
            net.minecraft.nbt.CompoundTag read = (net.minecraft.nbt.CompoundTag) getTag.invoke(null, stack);
            check(lines, "legacy read sees the write", read != null && "written".equals(read.getString("probe_key")));

            Object tool = from.invoke(null, stack);
            setDamage.invoke(tool, 5);
            net.minecraft.nbt.CompoundTag afterTool = (net.minecraft.nbt.CompoundTag) dataOf.invoke(null, stack);
            check(lines, "Neo Tinkers' tool write keeps it", "written".equals(afterTool.getString("probe_key"))
                    && afterTool.getCompound("tic_persistent").getInt("probe_level") == 3);
            lines.add("info\tafter tool write: damage=" + stack.getDamageValue() + " tool data=" + afterTool);

            net.minecraft.nbt.Tag saved = stack.save(server.registryAccess());
            net.minecraft.world.item.ItemStack loaded = net.minecraft.world.item.ItemStack.parse(server.registryAccess(), saved).orElseThrow();
            net.minecraft.nbt.CompoundTag loadedData = (net.minecraft.nbt.CompoundTag) dataOf.invoke(null, loaded);
            check(lines, "survives save and load", loadedData != null && "written".equals(loadedData.getString("probe_key"))
                    && loadedData.getCompound("tic_persistent").getInt("probe_level") == 3);

            net.minecraft.network.RegistryFriendlyByteBuf buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), server.registryAccess());
            net.minecraft.world.item.ItemStack.STREAM_CODEC.encode(buf, stack);
            net.minecraft.world.item.ItemStack synced = net.minecraft.world.item.ItemStack.STREAM_CODEC.decode(buf);
            net.minecraft.nbt.CompoundTag syncedData = (net.minecraft.nbt.CompoundTag) dataOf.invoke(null, synced);
            check(lines, "survives the network codec", syncedData != null && "written".equals(syncedData.getString("probe_key")));
            // a fresh tool with no data yet: the tag starts as its tool data
            net.minecraft.world.item.ItemStack fresh = new net.minecraft.world.item.ItemStack(stack.getItem());
            ((net.minecraft.nbt.CompoundTag) getOrCreateTag.invoke(null, fresh)).putString("probe_fresh", "x");
            Object freshTool = from.invoke(null, fresh);
            setDamage.invoke(freshTool, 0);
            net.minecraft.nbt.CompoundTag freshData = (net.minecraft.nbt.CompoundTag) dataOf.invoke(null, fresh);
            check(lines, "write to a fresh tool lands in tool data and stays", freshData != null && "x".equals(freshData.getString("probe_fresh"))
                    && !fresh.has(net.minecraft.core.component.DataComponents.CUSTOM_DATA));
            // 1.20.1 tag keys that became components: Unbreakable on a tool (Tinker's Newlife's Durandal), and on a plain item
            ((net.minecraft.nbt.CompoundTag) getOrCreateTag.invoke(null, fresh)).putBoolean("Unbreakable", true);
            check(lines, "Unbreakable in a tool's tag makes it unbreakable", fresh.has(net.minecraft.core.component.DataComponents.UNBREAKABLE));
            net.minecraft.world.item.ItemStack sword = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
            ((net.minecraft.nbt.CompoundTag) getOrCreateTag.invoke(null, sword)).putBoolean("Unbreakable", true);
            net.minecraft.nbt.CompoundTag swordTag = (net.minecraft.nbt.CompoundTag) getTag.invoke(null, sword);
            check(lines, "Unbreakable in an item's tag makes it unbreakable", sword.has(net.minecraft.core.component.DataComponents.UNBREAKABLE)
                    && swordTag.getBoolean("Unbreakable"));
            swordTag.remove("Unbreakable");
            check(lines, "removing Unbreakable makes it breakable again", !sword.has(net.minecraft.core.component.DataComponents.UNBREAKABLE));
        } catch (Throwable t) {
            lines.add("FAIL\terror\t" + t);
        }
        return lines;
    }

    private static void check(List<String> lines, String what, boolean ok) {
        lines.add((ok ? "ok" : "FAIL") + "\t" + what);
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
