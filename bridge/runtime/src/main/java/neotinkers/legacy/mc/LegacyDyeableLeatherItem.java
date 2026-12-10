package neotinkers.legacy.mc;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * Minecraft 1.20.1's {@code DyeableLeatherItem}: 1.21.1 keeps the dye color in a data component of any dyeable item. Items of
 * 1.20.1 addons that implemented it keep their color methods; leather armor itself no longer implements it.
 */
public interface LegacyDyeableLeatherItem {
    int DEFAULT_LEATHER_COLOR = 10511680;

    default boolean hasCustomColor(ItemStack stack) {
        return stack.has(net.minecraft.core.component.DataComponents.DYED_COLOR);
    }

    default int getColor(ItemStack stack) {
        return DyedItemColor.getOrDefault(stack, DEFAULT_LEATHER_COLOR);
    }

    default void clearColor(ItemStack stack) {
        stack.remove(net.minecraft.core.component.DataComponents.DYED_COLOR);
    }

    default void setColor(ItemStack stack, int color) {
        stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new DyedItemColor(color, true));
    }
}
