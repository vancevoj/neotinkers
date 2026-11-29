package neotinkers.legacy.mc;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.loot.LootTable;

/** Minecraft 1.20.1's {@code LootDataManager}: loot tables are a reloadable registry of the server in 1.21.1. */
public final class LootDataManager {
    private final MinecraftServer server;

    private LootDataManager(MinecraftServer server) {
        this.server = server;
    }

    /** 1.20.1 {@code MinecraftServer.getLootData()} */
    public static LootDataManager of(MinecraftServer server) {
        return new LootDataManager(server);
    }

    public LootTable getLootTable(ResourceLocation id) {
        return server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
    }
}
