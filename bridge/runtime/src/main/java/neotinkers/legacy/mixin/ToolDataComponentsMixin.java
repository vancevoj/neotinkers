package neotinkers.legacy.mixin;

import neotinkers.legacy.tinkers.LegacyToolComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import slimeknights.tconstruct.library.tools.nbt.ToolDataComponents;

/** Written tool data sets the data components its raw keys name (1.20.1 raw tool data was the item NBT other mods read). */
@Mixin(value = ToolDataComponents.class, remap = false)
public abstract class ToolDataComponentsMixin {
    @Inject(method = "setTag", at = @At("TAIL"))
    private static void neotinkersLegacy$pushComponents(ItemStack stack, CompoundTag tag, CallbackInfo ci) {
        LegacyToolComponents.push(stack, tag);
    }
}
