package neotinkers.legacy.mc;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootDataType;

/** Minecraft 1.20.1's {@code LootDataId}: a loot element's type and id (1.21.1 keys them per registry). */
public record LootDataId(LootDataType<?> type, ResourceLocation location) {
}
