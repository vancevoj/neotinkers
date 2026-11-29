package neotinkers.legacy.mc;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Enchantments are a data driven registry in 1.21.1: constants are ResourceKeys and every call takes a Holder.
 * Legacy code holding plain {@link Enchantment} values is served through the registries of the current side.
 * Before a world exists there are no enchantments, so constants resolve to null there.
 */
public final class LegacyEnchantments {
    private LegacyEnchantments() {
    }

    private static Registry<Enchantment> registry() {
        RegistryAccess access = LegacyContext.live();
        return access == null ? null : access.registry(Registries.ENCHANTMENT).orElse(null);
    }

    /** Vanilla enchantments built without a world, for 1.20.1 code reading them while mods load. */
    private static volatile HolderLookup.RegistryLookup<Enchantment> builtIn;
    private static final Map<Enchantment, ResourceKey<Enchantment>> BUILT_IN_KEYS = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /**
     * {@code Enchantments.SHARPNESS} and friends. Enchantments are data driven in 1.21.1 and only exist once a world is
     * loaded; 1.20.1 code often reads them while mods load (configs with max levels). Before a world exists the vanilla
     * definitions are used; {@link #holder} maps them back to the world's enchantments later.
     */
    public static Enchantment resolve(ResourceKey<Enchantment> key) {
        Registry<Enchantment> r = registry();
        Enchantment e = r == null ? null : r.get(key);
        return e != null ? e : builtIn(key);
    }

    private static Enchantment builtIn(ResourceKey<Enchantment> key) {
        HolderLookup.RegistryLookup<Enchantment> lookup = builtIn;
        if (lookup == null) {
            synchronized (LegacyEnchantments.class) {
                if (builtIn == null) {
                    try {
                        builtIn = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.ENCHANTMENT);
                    } catch (RuntimeException | LinkageError e) {
                        neotinkers.legacy.LegacyRuntime.LOG.warn("Vanilla enchantments are not available before a world loads", e);
                        return null;
                    }
                }
                lookup = builtIn;
            }
        }
        Enchantment e = lookup.get(key).map(Holder::value).orElse(null);
        if (e != null) {
            BUILT_IN_KEYS.put(e, key);
        }
        return e;
    }

    /** The enchantment behind a holder, for hooks that took the enchantment itself in 1.20.1. */
    public static Enchantment value(Holder<Enchantment> holder) {
        return holder.value();
    }

    public static Holder<Enchantment> holder(Enchantment enchantment) {
        Registry<Enchantment> r = registry();
        if (r == null) {
            // while mods load (Tinkers modules built from enchantment constants): a holder that resolves once a world exists
            ResourceKey<Enchantment> key = BUILT_IN_KEYS.get(enchantment);
            if (key != null) {
                return new LazyEnchantmentHolder(key);
            }
            throw new IllegalStateException("enchantments are not available before a world is loaded");
        }
        ResourceKey<Enchantment> builtInKey = r.getKey(enchantment) == null ? BUILT_IN_KEYS.get(enchantment) : null;
        if (builtInKey != null) {
            return r.getHolder(builtInKey).<Holder<Enchantment>>map(h -> h).orElseGet(() -> r.wrapAsHolder(enchantment));
        }
        return r.wrapAsHolder(enchantment);
    }

    public static int getEnchantmentLevel(ItemStack stack, Enchantment enchantment) {
        return enchantment == null ? 0 : stack.getEnchantmentLevel(holder(enchantment));
    }

    public static void enchant(ItemStack stack, Enchantment enchantment, int level) {
        stack.enchant(holder(enchantment), level);
    }

    public static int getItemEnchantmentLevel(Enchantment enchantment, ItemStack stack) {
        return enchantment == null ? 0 : EnchantmentHelper.getItemEnchantmentLevel(holder(enchantment), stack);
    }

    public static int getEnchantmentLevel(Enchantment enchantment, LivingEntity entity) {
        return enchantment == null ? 0 : EnchantmentHelper.getEnchantmentLevel(holder(enchantment), entity);
    }

    /** Stored enchantments for books, applied ones for everything else, as in 1.20.1. */
    public static Map<Enchantment, Integer> getEnchantments(ItemStack stack) {
        Map<Enchantment, Integer> out = new LinkedHashMap<>();
        for (var e : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
            out.put(e.getKey().value(), e.getIntValue());
        }
        return out;
    }

    public static void setEnchantments(Map<Enchantment, Integer> enchantments, ItemStack stack) {
        ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        for (Map.Entry<Enchantment, Integer> e : enchantments.entrySet()) {
            if (e.getValue() > 0) {
                mutable.set(holder(e.getKey()), e.getValue());
            }
        }
        EnchantmentHelper.setEnchantments(stack, mutable.toImmutable());
    }

    /** 1.21.1 runs the post attack effects of both sides at once, so only the attacker side call does the work. */
    public static void doPostDamageEffects(LivingEntity attacker, Entity target) {
        if (attacker.level() instanceof ServerLevel level) {
            EnchantmentHelper.doPostAttackEffects(level, target, attacker.damageSources().mobAttack(attacker));
        }
    }

    public static void doPostHurtEffects(LivingEntity victim, Entity attacker) {
    }

    /** Looting level of the killer's gear; the loot context no longer carries it. */
    public static int lootingModifier(LootContext context) {
        Entity killer = context.getParamOrNull(LootContextParams.ATTACKING_ENTITY);
        if (!(killer instanceof LivingEntity living)) {
            return 0;
        }
        HolderLookup.RegistryLookup<Enchantment> lookup = context.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        return lookup.get(Enchantments.LOOTING).map(h -> EnchantmentHelper.getEnchantmentLevel(h, living)).orElse(0);
    }

    public static boolean isCurse(Enchantment enchantment) {
        return holder(enchantment).is(EnchantmentTags.CURSE);
    }

    /** 1.20.1 protection from armor enchantments (the ProtectionEnchantment formula), without the 1.21.1 entity hooks */
    public static int getDamageProtection(Iterable<ItemStack> armor, net.minecraft.world.damagesource.DamageSource source) {
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return 0;
        }
        int total = 0;
        for (ItemStack stack : armor) {
            total += getItemEnchantmentLevel(resolve(Enchantments.PROTECTION), stack);
            if (source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)) {
                total += getItemEnchantmentLevel(resolve(Enchantments.FIRE_PROTECTION), stack) * 2;
            }
            if (source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)) {
                total += getItemEnchantmentLevel(resolve(Enchantments.FEATHER_FALLING), stack) * 3;
            }
            if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
                total += getItemEnchantmentLevel(resolve(Enchantments.BLAST_PROTECTION), stack) * 2;
            }
            if (source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)) {
                total += getItemEnchantmentLevel(resolve(Enchantments.PROJECTILE_PROTECTION), stack) * 2;
            }
        }
        return total;
    }

    /** Forge's {@code getAllEnchantments()}: stored and modifier given enchantments, by enchantment */
    public static Map<Enchantment, Integer> getAllEnchantments(ItemStack stack) {
        Map<Enchantment, Integer> out = new java.util.LinkedHashMap<>();
        net.minecraft.world.item.enchantment.ItemEnchantments all = stack.getAllEnchantments(
                LegacyContext.registries().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT));
        for (it.unimi.dsi.fastutil.objects.Object2IntMap.Entry<Holder<Enchantment>> e : all.entrySet()) {
            out.put(e.getKey().value(), e.getIntValue());
        }
        return out;
    }

    /** {@code EnchantmentHelper.getMobLooting(entity)}: the looting level of the entity's equipment. */
    public static int getMobLooting(net.minecraft.world.entity.LivingEntity entity) {
        return net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(
                entity.level().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                        .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.LOOTING), entity);
    }
}
