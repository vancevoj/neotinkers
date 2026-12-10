package neotinkers.legacy.mc;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * A translated 1.20.1 entity that overrode {@code Entity.doEnchantDamageEffects(attacker, target)}, which 1.21.1 removed (its
 * work moved into {@code EnchantmentHelper.doPostAttackEffects}). The override is renamed to this method and runs when the
 * entity hits something in melee, before the enchantment effects, as on 1.20.1.
 */
public interface LegacyEnchantDamageEffects {
    void neotinkers$doEnchantDamageEffects(LivingEntity attacker, Entity target);
}
