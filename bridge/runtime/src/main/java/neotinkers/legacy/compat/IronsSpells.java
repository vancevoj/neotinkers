package neotinkers.legacy.compat;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Iron's Spells 'n Spellbooks members that moved between its 1.20.1 and 1.21.1 versions. Needs nothing from Iron's Spells:
 * its 1.21.1 packets are NeoForge payloads.
 */
public final class IronsSpells {
    private IronsSpells() {
    }

    /**
     * {@code new SchoolType(id, focus, name, powerAttribute, resistAttribute, castSound, damageType, needsLearning, allowLooting)}:
     * the attributes and the sound were suppliers on 1.20.1 and are holders on 1.21.1. Schools are made while mods load,
     * before those exist, so the holders resolve when first used.
     */
    public static io.redspace.ironsspellbooks.api.spells.SchoolType schoolType(net.minecraft.resources.ResourceLocation id,
            net.minecraft.tags.TagKey<net.minecraft.world.item.Item> focus, net.minecraft.network.chat.Component name,
            java.util.function.Supplier<net.minecraft.world.entity.ai.attributes.Attribute> power,
            java.util.function.Supplier<net.minecraft.world.entity.ai.attributes.Attribute> resistance,
            java.util.function.Supplier<net.minecraft.sounds.SoundEvent> castSound,
            net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> damageType, boolean needsLearning, boolean allowLooting) {
        return new io.redspace.ironsspellbooks.api.spells.SchoolType(id, focus, name,
                neotinkers.legacy.mc.LazyRegistryHolder.of(power, net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE),
                neotinkers.legacy.mc.LazyRegistryHolder.of(resistance, net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE),
                neotinkers.legacy.mc.LazyRegistryHolder.of(castSound, net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT),
                damageType, needsLearning, allowLooting);
    }

    /**
     * {@code SchoolRegistry.REGISTRY}: a supplier of the Forge registry on 1.20.1, a NeoForge registry on 1.21.1, handed out as
     * the 1.20.1 type over the real registry.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.function.Supplier<neotinkers.legacy.forge.registries.IForgeRegistry<Object>> schoolRegistry() {
        return () -> {
            try {
                Class<?> schools = Class.forName("io.redspace.ironsspellbooks.api.registry.SchoolRegistry", true, IronsSpells.class.getClassLoader());
                net.minecraft.core.Registry registry = (net.minecraft.core.Registry) schools.getField("REGISTRY").get(null);
                net.minecraft.resources.ResourceKey key = (net.minecraft.resources.ResourceKey) schools.getField("SCHOOL_REGISTRY_KEY").get(null);
                return new neotinkers.legacy.forge.registries.LegacyRegistry<>(key, () -> registry);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Iron's Spells has no SchoolRegistry.REGISTRY", e);
            }
        };
    }

    /** {@code inkItem.fluid()}: a supplier on 1.20.1, a holder on 1.21.1 */
    @SuppressWarnings("unchecked")
    public static java.util.function.Supplier<net.minecraft.world.level.material.Fluid> inkFluid(Object ink) {
        try {
            net.minecraft.core.Holder<net.minecraft.world.level.material.Fluid> holder =
                    (net.minecraft.core.Holder<net.minecraft.world.level.material.Fluid>) ink.getClass().getMethod("fluid").invoke(ink);
            return holder::value;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Iron's Spells ink has no fluid()", e);
        }
    }

    /** {@code CinderousRarity.CINDEROUS_RARITY}: an enum extension of {@code Rarity} on 1.21.1, read through its proxy */
    public static net.minecraft.world.item.Rarity cinderousRarity() {
        try {
            Object proxy = Class.forName("io.redspace.ironsspellbooks.render.CinderousRarity", true, IronsSpells.class.getClassLoader())
                    .getField("CINDEROUS_RARITY_PROXY").get(null);
            return (net.minecraft.world.item.Rarity) ((net.neoforged.fml.common.asm.enumextension.EnumProxy<?>) proxy).getValue();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return net.minecraft.world.item.Rarity.EPIC; // what the cinderous rarity extends
        }
    }

    /**
     * {@code io.redspace.ironsspellbooks.setup.PacketDistributor.sendToPlayer(player, packet)}: Iron's Spells' own sender on
     * 1.20.1, NeoForge's {@link PacketDistributor} on 1.21.1, where every Iron's Spells packet is a payload.
     */
    public static void sendToPlayer(ServerPlayer player, Object packet) {
        if (packet instanceof CustomPacketPayload payload) {
            PacketDistributor.sendToPlayer(player, payload);
        } else {
            throw new IllegalArgumentException("Not an Iron's Spells 1.21.1 packet: " + packet);
        }
    }
}
