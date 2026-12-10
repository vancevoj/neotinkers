package neotinkers.legacy.mixin;

import neotinkers.legacy.mc.LegacyEnchantDamageEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Melee hits of entities with a 1.20.1 {@code doEnchantDamageEffects} override run it first, as 1.20.1 did ({@link LegacyEnchantDamageEffects}). */
@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentHelperMixin {
    @Inject(method = "doPostAttackEffects", at = @At("HEAD"))
    private static void neotinkersLegacy$doEnchantDamageEffects(ServerLevel level, Entity target, DamageSource source, CallbackInfo ci) {
        Entity attacker = source.getEntity();
        if (attacker instanceof LegacyEnchantDamageEffects legacy && attacker instanceof LivingEntity living && source.getDirectEntity() == attacker) {
            legacy.neotinkers$doEnchantDamageEffects(living, target);
        }
    }
}
