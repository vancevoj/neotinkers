package neotinkers.legacy.forge.common;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.IShearable;

import java.util.List;

/**
 * Calls to Forge's {@code IForgeShearable}, which is NeoForge's {@link IShearable} with an extra player argument and
 * without the fortune level (fortune is part of the loot context in 1.21.1).
 */
public final class LegacyShearable {
    private LegacyShearable() {
    }

    public static boolean isShearable(IShearable target, ItemStack item, Level level, BlockPos pos) {
        return target.isShearable(null, item, level, pos);
    }

    public static List<ItemStack> onSheared(IShearable target, Player player, ItemStack item, Level level, BlockPos pos, int fortune) {
        return target.onSheared(player, item, level, pos);
    }

    /** The fortune argument for addon {@code onSheared} overrides called by NeoForge (fortune applies through loot). */
    public static int noFortune() {
        return 0;
    }
}
