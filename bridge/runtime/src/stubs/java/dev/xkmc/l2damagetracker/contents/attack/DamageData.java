// Compile only stub of the L2 Damage Tracker 3 (1.21.1, xkmc, LGPL) damage data views; never packaged.
package dev.xkmc.l2damagetracker.contents.attack;

public interface DamageData {
    net.neoforged.neoforge.common.damagesource.DamageContainer getContainer();

    net.minecraft.world.damagesource.DamageSource getSource();

    net.minecraft.world.entity.LivingEntity getTarget();

    net.minecraft.world.entity.LivingEntity getAttacker();

    float getDamageOriginal();

    float getStrength();

    interface PostSetup extends DamageData {
        net.minecraft.world.item.ItemStack getWeapon();
    }

    interface Attack extends PostSetup {
    }

    interface Offence extends PostSetup {
        void addHurtModifier(DamageModifier modifier);
    }

    interface OffenceMax extends PostSetup {
        float getDamageIncoming();
    }

    interface Defence extends OffenceMax {
        void addDealtModifier(DamageModifier modifier);
    }

    interface DefenceMax extends OffenceMax {
        float getDamageFinal();
    }
}
