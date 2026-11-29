package neotinkers.legacy.mc;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.UUID;

/** Mob effects are Holders in 1.21.1: legacy code passing a MobEffect gets it wrapped here. */
public final class LegacyEffects {
    private LegacyEffects() {
    }

    public static Holder<MobEffect> holder(MobEffect effect) {
        return BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect);
    }

    public static boolean hasEffect(LivingEntity entity, MobEffect effect) {
        return entity.hasEffect(holder(effect));
    }

    public static MobEffectInstance getEffect(LivingEntity entity, MobEffect effect) {
        return entity.getEffect(holder(effect));
    }

    public static boolean removeEffect(LivingEntity entity, MobEffect effect) {
        return entity.removeEffect(holder(effect));
    }

    public static MobEffect effectOf(MobEffectInstance instance) {
        return instance.getEffect().value();
    }

    public static MobEffectInstance instance(MobEffect effect) {
        return new MobEffectInstance(holder(effect));
    }

    public static MobEffectInstance instance(MobEffect effect, int duration) {
        return new MobEffectInstance(holder(effect), duration);
    }

    public static MobEffectInstance instance(MobEffect effect, int duration, int amplifier) {
        return new MobEffectInstance(holder(effect), duration, amplifier);
    }

    public static MobEffectInstance instance(MobEffect effect, int duration, int amplifier, boolean ambient, boolean visible) {
        return new MobEffectInstance(holder(effect), duration, amplifier, ambient, visible);
    }

    public static MobEffectInstance instance(MobEffect effect, int duration, int amplifier, boolean ambient, boolean visible, boolean showIcon) {
        return new MobEffectInstance(holder(effect), duration, amplifier, ambient, visible, showIcon);
    }

    public static MobEffectInstance instance(MobEffect effect, int duration, int amplifier, boolean ambient, boolean visible, boolean showIcon,
                                             MobEffectInstance hidden) {
        return new MobEffectInstance(holder(effect), duration, amplifier, ambient, visible, showIcon, hidden);
    }

    /** The legacy modifier id was a UUID string. */
    public static MobEffect addAttributeModifier(MobEffect effect, Attribute attribute, String uuid, double amount,
                                                 AttributeModifier.Operation operation) {
        return effect.addAttributeModifier(LegacyAttributes.holder(attribute), LegacyAttributes.id(UUID.fromString(uuid)), amount, operation);
    }

    /** A legacy {@code applyEffectTick} returned nothing; in 1.21.1 false would remove the effect. */
    public static boolean keepEffect() {
        return true;
    }

    public static MobEffectInstance removeEffectNoUpdate(LivingEntity entity, MobEffect effect) {
        return entity.removeEffectNoUpdate(holder(effect));
    }
}
