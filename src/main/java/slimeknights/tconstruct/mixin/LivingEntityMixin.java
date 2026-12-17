package slimeknights.tconstruct.mixin;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.library.tools.item.ModifiableItem;

/**
 * Keeps held armor (shields, staffs, melting pan) going to the offhand when equipped by dispensers or mobs.
 * <p>
 * NeoForge 26.4.0.34 removed the item hook that picked the equipment slot of a stack. Its replacement, the equippable component,
 * is set on the item and cannot follow the held armor tag, so the slot from {@link ModifiableItem#getEquipmentSlot(ItemStack)}
 * is applied here, where the removed hook was called.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
  @Inject(method = "getEquipmentSlotForItem(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/EquipmentSlot;", at = @At("HEAD"), cancellable = true)
  private void tconstruct$heldArmorSlot(ItemStack stack, CallbackInfoReturnable<EquipmentSlot> cir) {
    if (stack.getItem() instanceof ModifiableItem modifiable) {
      EquipmentSlot slot = modifiable.getEquipmentSlot(stack);
      if (slot != null) {
        cir.setReturnValue(slot);
      }
    }
  }
}
