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

    /** 1.20.1 getKeys(type): the ids in that loot registry */
    public java.util.Collection<ResourceLocation> getKeys(net.minecraft.world.level.storage.loot.LootDataType<?> type) {
        return server.reloadableRegistries().getKeys(type.registryKey());
    }

    /** 1.20.1 getElement(id): the loot table, condition or function with that id, or null */
    public Object getElement(LootDataId id) {
        if (id.type() == net.minecraft.world.level.storage.loot.LootDataType.TABLE) {
            return getLootTable(id.location());
        }
        return server.reloadableRegistries().get().registry(id.type().registryKey()).map(r -> (Object) r.get(id.location())).orElse(null);
    }
}
