package neotinkers.legacy.mc;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * A translated 1.20.1 item that overrode Forge's {@code onArmorTick} (gone in NeoForge). The override is renamed to this
 * method, and the runtime's Inventory.tick hook calls it for worn armor, as Forge's default onInventoryTick did.
 */
public interface LegacyArmorTick {
    void neotinkers$onArmorTick(ItemStack stack, Level level, Player player);
}
