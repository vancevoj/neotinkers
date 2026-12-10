package neotinkers.legacy.compat.l2;

import dev.xkmc.l2damagetracker.contents.attack.DamageData;
import dev.xkmc.l2damagetracker.contents.attack.DamageModifier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import neotinkers.legacy.forge.event.entity.living.LivingHurtEvent;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * L2 Damage Tracker 1 (1.20.1) {@code AttackCache}, the one object its listeners got for every stage of an attack. Damage
 * Tracker 3 hands each stage its own damage data view; this wraps the view of the stage a 1.20.1 hook belongs to.
 */
public final class LegacyAttackCache {
    private static final AtomicInteger IDS = new AtomicInteger();
    private final DamageData data;

    private LegacyAttackCache(DamageData data) {
        this.data = data;
    }

    /** The view of the stage, for addons that need more than this class offers */
    public DamageData data() {
        return data;
    }

    public LivingEntity getAttackTarget() {
        return data.getTarget();
    }

    public LivingEntity getAttacker() {
        return data.getAttacker();
    }

    public DamageSource getSource() {
        return data.getSource();
    }

    public ItemStack getWeapon() {
        return data instanceof DamageData.PostSetup setup ? setup.getWeapon() : ItemStack.EMPTY;
    }

    public float getStrength() {
        return data.getStrength();
    }

    /** Damage dealt: the final damage once known, else the incoming or the original damage */
    public float getDamageDealt() {
        if (data instanceof DamageData.DefenceMax max) {
            return max.getDamageFinal();
        }
        if (data instanceof DamageData.OffenceMax max) {
            return max.getDamageIncoming();
        }
        return data.getDamageOriginal();
    }

    public float getPreDamage() {
        return data instanceof DamageData.OffenceMax max ? max.getDamageIncoming() : data.getDamageOriginal();
    }

    public void addDealtModifier(DamageModifier modifier) {
        if (data instanceof DamageData.Defence defence) {
            defence.addDealtModifier(modifier);
        } else if (data instanceof DamageData.Offence offence) {
            offence.addHurtModifier(modifier);
        }
    }

    public void addHurtModifier(DamageModifier modifier) {
        if (data instanceof DamageData.Offence offence) {
            offence.addHurtModifier(modifier);
        } else if (data instanceof DamageData.Defence defence) {
            defence.addDealtModifier(modifier);
        }
    }

    /* Converters for the override bridges of 1.20.1 hooks (each takes the view the 1.21.1 hook gets) */

    public static LegacyAttackCache offence(DamageData.Offence data) {
        return new LegacyAttackCache(data);
    }

    public static LegacyAttackCache defence(DamageData.Defence data) {
        return new LegacyAttackCache(data);
    }

    public static LegacyAttackCache defenceMax(DamageData.DefenceMax data) {
        return new LegacyAttackCache(data);
    }

    public static ItemStack offenceWeapon(DamageData.Offence data) {
        return data.getWeapon();
    }

    public static ItemStack defenceWeapon(DamageData.Defence data) {
        return data.getWeapon();
    }

    /** A Forge hurt event over the damage container of the stage (setting the amount sets the damage) */
    public static LivingHurtEvent hurtEvent(DamageData.Offence data) {
        return LivingHurtEvent.of(new LivingIncomingDamageEvent(data.getTarget(), data.getContainer()));
    }

    /* Damage Tracker 3 modifiers carry an id; 1.20.1 ones had none */

    private static ResourceLocation nextId() {
        return ResourceLocation.fromNamespaceAndPath("neotinkers_legacy", "l2_damage/" + IDS.incrementAndGet());
    }

    public static DamageModifier nonlinearMiddle(int order, it.unimi.dsi.fastutil.floats.Float2FloatFunction func) {
        return DamageModifier.nonlinearMiddle(order, func, nextId());
    }

    public static DamageModifier nonlinearPre(int order, it.unimi.dsi.fastutil.floats.Float2FloatFunction func) {
        return DamageModifier.nonlinearPre(order, func, nextId());
    }

    public static DamageModifier nonlinearFinal(int order, it.unimi.dsi.fastutil.floats.Float2FloatFunction func) {
        return DamageModifier.nonlinearFinal(order, func, nextId());
    }

    public static DamageModifier multAttr(float value) {
        return DamageModifier.multAttr(value, nextId());
    }

    public static DamageModifier add(float value) {
        return DamageModifier.add(value, nextId());
    }

    public static DamageModifier multBase(float value) {
        return DamageModifier.multBase(value, nextId());
    }

    public static DamageModifier multTotal(float value) {
        return DamageModifier.multTotal(value, nextId());
    }

    public static DamageModifier addExtra(float value) {
        return DamageModifier.addExtra(value, nextId());
    }
}
