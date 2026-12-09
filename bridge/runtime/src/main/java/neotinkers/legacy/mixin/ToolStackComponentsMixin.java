package neotinkers.legacy.mixin;

import neotinkers.legacy.tinkers.LegacyToolComponents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;

/** A tool read from a stack gets the current value of the data components its raw data mirrors. */
@Mixin(value = ToolStack.class, remap = false)
public abstract class ToolStackComponentsMixin {
    @Inject(method = "from(Lnet/minecraft/world/item/ItemStack;Z)Lslimeknights/tconstruct/library/tools/nbt/ToolStack;", at = @At("RETURN"))
    private static void neotinkersLegacy$pullOnRead(ItemStack stack, boolean copyNbt, CallbackInfoReturnable<ToolStack> cir) {
        LegacyToolComponents.pull(stack, cir.getReturnValue().getRestrictedNBT());
    }

    @Inject(method = "refreshTag", at = @At("TAIL"))
    private void neotinkersLegacy$pullOnRefresh(ItemStack stack, CallbackInfo ci) {
        LegacyToolComponents.pull(stack, ((ToolStack) (Object) this).getRestrictedNBT());
    }
}
