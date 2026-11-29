package neotinkers.legacy.mixin;

import neotinkers.legacy.mc.LegacyEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.20.1 {@code MobEffect.addAttributeModifiers} and {@code removeAttributeModifiers} received the entity; the 1.21.1
 * ones only get its attribute map. The entity is remembered while the game applies or removes effect attributes, so a
 * translated effect still gets it.
 */
@Mixin(value = LivingEntity.class, remap = false)
public abstract class LivingEntityEffectsMixin {
    @Unique
    private LivingEntity neotinkersLegacy$previousTarget;

    @Inject(method = "onEffectAdded", at = @At("HEAD"))
    private void neotinkersLegacy$addedHead(MobEffectInstance effect, Entity source, CallbackInfo ci) {
        neotinkersLegacy$previousTarget = LegacyEffects.pushEffectTarget((LivingEntity) (Object) this);
    }

    @Inject(method = "onEffectAdded", at = @At("RETURN"))
    private void neotinkersLegacy$addedReturn(MobEffectInstance effect, Entity source, CallbackInfo ci) {
        LegacyEffects.popEffectTarget(neotinkersLegacy$previousTarget);
    }

    @Inject(method = "onEffectUpdated", at = @At("HEAD"))
    private void neotinkersLegacy$updatedHead(MobEffectInstance effect, boolean forced, Entity source, CallbackInfo ci) {
        neotinkersLegacy$previousTarget = LegacyEffects.pushEffectTarget((LivingEntity) (Object) this);
    }

    @Inject(method = "onEffectUpdated", at = @At("RETURN"))
    private void neotinkersLegacy$updatedReturn(MobEffectInstance effect, boolean forced, Entity source, CallbackInfo ci) {
        LegacyEffects.popEffectTarget(neotinkersLegacy$previousTarget);
    }

    @Inject(method = "onEffectRemoved", at = @At("HEAD"))
    private void neotinkersLegacy$removedHead(MobEffectInstance effect, CallbackInfo ci) {
        neotinkersLegacy$previousTarget = LegacyEffects.pushEffectTarget((LivingEntity) (Object) this);
    }

    @Inject(method = "onEffectRemoved", at = @At("RETURN"))
    private void neotinkersLegacy$removedReturn(MobEffectInstance effect, CallbackInfo ci) {
        LegacyEffects.popEffectTarget(neotinkersLegacy$previousTarget);
    }
}
