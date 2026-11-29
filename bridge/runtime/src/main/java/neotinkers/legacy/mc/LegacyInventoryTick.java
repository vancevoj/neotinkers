package neotinkers.legacy.mc;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * A translated 1.20.1 item that overrode Forge's {@code onInventoryTick} (gone in NeoForge). The override is renamed to this
 * method, and the runtime's Inventory.tick hook calls it for each slot, with the global slot index, as Forge did.
 */
public interface LegacyInventoryTick {
    void neotinkers$onInventoryTick(ItemStack stack, Level level, Player player, int slotIndex, int selectedIndex);
}
