package neotinkers.legacy.mixin;

import neotinkers.legacy.tinkers.LegacyArrowDispense;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.tools.logic.ModifiableArrowDispenserBehavior;

/**
 * Dispensed Tinkers arrows come from {@link LegacyArrowDispense#getProjectile}, the 1.20.1 hook addons inject into; shot the
 * same way Neo Tinkers' does (power 1.1, inaccuracy 6).
 */
@Mixin(value = ModifiableArrowDispenserBehavior.class, remap = false)
public abstract class ArrowDispenserMixin {
    @Inject(method = "execute(Lnet/minecraft/core/dispenser/BlockSource;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$legacyProjectile(BlockSource source, ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
        Level level = source.level();
        Position position = DispenserBlock.getDispensePosition(source);
        Direction direction = source.state().getValue(DispenserBlock.FACING);
        Projectile projectile = LegacyArrowDispense.INSTANCE.getProjectile(level, position, stack);
        projectile.shoot(direction.getStepX(), direction.getStepY() + 0.1F, direction.getStepZ(), 1.1F, 6.0F);
        level.addFreshEntity(projectile);
        stack.shrink(1);
        cir.setReturnValue(stack);
    }
}
