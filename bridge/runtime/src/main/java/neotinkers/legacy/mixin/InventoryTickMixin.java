package neotinkers.legacy.mixin;

import neotinkers.legacy.mc.LegacyItemHooks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Inventory ticks reach legacy items' Forge onInventoryTick and onArmorTick as on Forge; other items tick as before. */
@Mixin(Inventory.class)
public abstract class InventoryTickMixin {
    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;inventoryTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;IZ)V"))
    private void neotinkersLegacy$inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        LegacyItemHooks.inventoryTick((Inventory) (Object) this, stack, level, entity, slot, selected);
    }
}
