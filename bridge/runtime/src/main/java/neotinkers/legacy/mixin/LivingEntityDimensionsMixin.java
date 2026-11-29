package neotinkers.legacy.mixin;

import neotinkers.legacy.mc.LegacyEntity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Legacy entities' own getDimensions ({@link neotinkers.legacy.mc.LegacyEntityDimensions}) replaces the final one. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDimensionsMixin {
    @Inject(method = "getDimensions", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$getDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        EntityDimensions legacy = LegacyEntity.legacyDimensions((LivingEntity) (Object) this, pose);
        if (legacy != null) {
            cir.setReturnValue(legacy);
        }
    }
}
