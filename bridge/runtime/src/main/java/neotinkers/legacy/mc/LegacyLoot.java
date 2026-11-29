package neotinkers.legacy.mc;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/** Loot table ids that became ResourceKeys in 1.21.1. */
public final class LegacyLoot {
    private LegacyLoot() {
    }

    public static final ResourceLocation EMPTY = BuiltInLootTables.EMPTY.location();

    public static ResourceLocation getLootTable(Block block) {
        return block.getLootTable().location();
    }
}
