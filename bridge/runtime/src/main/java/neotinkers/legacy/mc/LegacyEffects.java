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

    /**
     * 1.20.1 {@code Potions.EMPTY}: 1.21.1 has no empty potion. This one is never registered; potion setters treat it as
     * "no potion".
     */
    public static final net.minecraft.world.item.alchemy.Potion EMPTY_POTION = new net.minecraft.world.item.alchemy.Potion();

    private static net.minecraft.world.item.alchemy.PotionContents cloudContents(net.minecraft.world.entity.AreaEffectCloud cloud) {
        return ((neotinkers.legacy.mixin.AreaEffectCloudAccess) cloud).getNeotinkersLegacyPotionContents();
    }

    /** {@code AreaEffectCloud.setPotion(potion)}: the potion is part of the cloud's potion contents now. */
    public static void setCloudPotion(net.minecraft.world.entity.AreaEffectCloud cloud, net.minecraft.world.item.alchemy.Potion potion) {
        net.minecraft.world.item.alchemy.PotionContents c = cloudContents(cloud);
        java.util.Optional<Holder<net.minecraft.world.item.alchemy.Potion>> p = potion == null || potion == EMPTY_POTION
                ? java.util.Optional.empty() : java.util.Optional.of(BuiltInRegistries.POTION.wrapAsHolder(potion));
        cloud.setPotionContents(new net.minecraft.world.item.alchemy.PotionContents(p, c.customColor(), c.customEffects()));
    }

    /** {@code AreaEffectCloud.setFixedColor(color)}: the custom color of the cloud's potion contents now. */
    public static void setCloudColor(net.minecraft.world.entity.AreaEffectCloud cloud, int color) {
        net.minecraft.world.item.alchemy.PotionContents c = cloudContents(cloud);
        cloud.setPotionContents(new net.minecraft.world.item.alchemy.PotionContents(c.potion(), java.util.Optional.of(color), c.customEffects()));
    }

    private static final ThreadLocal<LivingEntity> EFFECT_TARGET = new ThreadLocal<>();

    /** Set by the runtime around the game's effect attribute calls: the entity the legacy override expects. */
    public static LivingEntity pushEffectTarget(LivingEntity entity) {
        LivingEntity old = EFFECT_TARGET.get();
        EFFECT_TARGET.set(entity);
        return old;
    }

    public static void popEffectTarget(LivingEntity previous) {
        EFFECT_TARGET.set(previous);
    }

    /** The entity whose effect attributes change ({@code MobEffect.addAttributeModifiers} lost the entity argument). */
    public static LivingEntity effectTarget() {
        return EFFECT_TARGET.get();
    }

    /** {@code MobEffectEvent.Remove.getEffect()} returned the effect. */
    public static MobEffect removedEffect(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Remove event) {
        return event.getEffect().value();
    }

    /** {@code VanillaGameEvent.getVanillaEvent()} returned the game event. */
    public static net.minecraft.world.level.gameevent.GameEvent vanillaEvent(net.neoforged.neoforge.event.VanillaGameEvent event) {
        return event.getVanillaEvent().value();
    }
}
