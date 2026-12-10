package neotinkers.legacy.mixin;

import neotinkers.legacy.compat.iceandfire.DragonArmor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ice and Fire: Community Edition draws dragon armor by the item's armor type, which is fixed per item. Tinkers dragon armor
 * of an addon (Extended Tinker) is one item for every material: it is drawn with the armor type of its head material.
 * Skipped when Community Edition is not installed.
 */
@Pseudo
@Mixin(targets = "com.iafenvoy.iceandfire.render.entity.feature.DragonArmorFeatureRenderer", remap = false)
public abstract class DragonArmorTextureMixin {
    @Inject(method = "getArmorTexture", at = @At("HEAD"), cancellable = true, remap = false)
    private static void neotinkersLegacy$tinkersArmor(ItemStack stack, EquipmentSlot slot, CallbackInfoReturnable<ResourceLocation> cir) {
        ResourceLocation texture = DragonArmor.texture(stack, slot);
        if (texture != null) {
            cir.setReturnValue(texture);
        }
    }
}
