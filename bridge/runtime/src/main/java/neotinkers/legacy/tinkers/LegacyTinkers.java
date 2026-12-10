package neotinkers.legacy.tinkers;

import neotinkers.legacy.forge.common.capabilities.Capability;
import neotinkers.legacy.forge.common.util.LazyOptional;
import neotinkers.legacy.mc.LegacyAttributes;
import neotinkers.legacy.mc.LegacyEnchantments;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import slimeknights.tconstruct.common.TinkerEffect;
import slimeknights.tconstruct.library.modifiers.hook.behavior.EnchantmentModifierHook;
import slimeknights.tconstruct.library.modifiers.modules.build.EnchantmentModule;
import slimeknights.tconstruct.library.modifiers.modules.technical.SlotInChargeModule;
import slimeknights.tconstruct.library.tools.capability.EntityModifierCapability;
import slimeknights.tconstruct.library.tools.capability.TinkerDataCapability;
import slimeknights.tconstruct.library.tools.capability.ToolCapabilityProvider;
import slimeknights.tconstruct.library.tools.context.EquipmentContext;
import slimeknights.tconstruct.library.tools.helper.TooltipBuilder;
import slimeknights.tconstruct.library.tools.stat.INumericToolStat;

import java.util.Map;
import java.util.UUID;

/** The few places where the Neo Tinkers' API differs from Tinkers' Construct 3 for 1.20.1. */
public final class LegacyTinkers {
    /** 1.20.1 {@code AttributesModifierHook.HELD_ARMOR_UUID}: one UUID per hand, the values Tinkers' Construct 1.20.1 used */
    private static final java.util.UUID[] HELD_ARMOR_UUID = {
            java.util.UUID.fromString("00a1a5fe-43b5-4849-8660-de9aa497736a"),
            java.util.UUID.fromString("6776fd7e-4b22-4cdf-a0bc-bb8d2ad1f0bf")};

    /** {@code AttributesModifierHook.HELD_ARMOR_UUID}, gone in 1.21.1 where modifiers are named by id (a copy each call) */
    public static java.util.UUID[] heldArmorUuid() {
        return HELD_ARMOR_UUID.clone();
    }

    /** Tinkers' entity modifier data, a data attachment in Neo Tinkers', reached the way 1.20.1 code asks for it. */
    private static final Capability<TinkerDataCapability.Holder> TINKER_DATA = Capability.forEntity("tconstruct:modifier_data",
            entity -> entity instanceof LivingEntity living ? TinkerDataCapability.getData(living) : null);

    private LegacyTinkers() {
    }

    /** {@code TinkerDataCapability.CAPABILITY}: {@code entity.getCapability(it)} answers with the entity's attachment. */
    public static Capability<TinkerDataCapability.Holder> tinkerDataCapability() {
        return TINKER_DATA;
    }

    /** Mantle's {@code SynchronizedDeferredRegister.create(IForgeRegistry, modId)}: Neo Mantle takes the registry key. */
    public static <T> slimeknights.mantle.registration.deferred.SynchronizedDeferredRegister<T> synchronizedRegister(
            neotinkers.legacy.forge.registries.IForgeRegistry<T> registry, String modId) {
        return slimeknights.mantle.registration.deferred.SynchronizedDeferredRegister.create(registry.getRegistryKey(), modId);
    }

    /** The legacy modifier id was a UUID string. */
    public static TinkerEffect addAttributeModifier(TinkerEffect effect, Attribute attribute, String uuid, double amount,
                                                    AttributeModifier.Operation operation) {
        return effect.addAttributeModifier(LegacyAttributes.holder(attribute), LegacyAttributes.id(UUID.fromString(uuid)), amount, operation);
    }

    public static TooltipBuilder addWithAttribute(TooltipBuilder builder, INumericToolStat<?> stat, Attribute attribute) {
        return builder.addWithAttribute(stat, LegacyAttributes.holder(attribute));
    }

    /**
     * Per stack tool capability providers are gone: Neo Tinkers' registers the tool capabilities for every modifiable
     * item itself, so legacy code creating one (in Forge's never called {@code initCapabilities}) gets nothing.
     */
    public static ToolCapabilityProvider toolCapabilityProvider(ItemStack stack) {
        return null;
    }

    /* Tinkers API members whose arguments changed between 3.12 on 1.20.1 and Neo Tinkers' */

    public static int getEnchantmentLevel(ItemStack stack, Enchantment enchantment) {
        return EnchantmentModifierHook.getEnchantmentLevel(stack, LegacyEnchantments.holder(enchantment));
    }

    /** 1.20.1 wrapped the tinker data in a capability optional */
    public static LazyOptional<TinkerDataCapability.Holder> getTinkerData(EquipmentContext context) {
        return LazyOptional.ofNullable(context.getTinkerData());
    }

    public static boolean isInCharge(LazyOptional<TinkerDataCapability.Holder> data, TinkerDataCapability.TinkerDataKey<SlotInChargeModule.SlotInCharge> key, EquipmentSlot slot) {
        return SlotInChargeModule.isInCharge(data.resolve().orElse(null), key, slot);
    }

    public static int getLevel(LazyOptional<TinkerDataCapability.Holder> data, TinkerDataCapability.TinkerDataKey<SlotInChargeModule.SlotInCharge> key, EquipmentSlot slot) {
        return SlotInChargeModule.getLevel(data.resolve().orElse(null), key, slot);
    }

    /** Tinkers' entity modifiers, an attachment in Neo Tinkers', as the 1.20.1 capability */
    private static final Capability<EntityModifierCapability.EntityModifiers> ENTITY_MODIFIERS = Capability.forEntity("tconstruct:entity_modifiers",
            entity -> EntityModifierCapability.supportCapability(entity) ? EntityModifierCapability.getCapability(entity) : null);

    public static Capability<EntityModifierCapability.EntityModifiers> entityModifierCapability() {
        return ENTITY_MODIFIERS;
    }

    /** The enchantment map holds holders in Neo Tinkers' */
    public static void addEnchantment(Map<Holder<Enchantment>, Integer> map, Enchantment enchantment, int amount) {
        EnchantmentModifierHook.addEnchantment(map, LegacyEnchantments.holder(enchantment), amount);
    }

    public static EnchantmentModule.Constant enchantmentConstant(Enchantment enchantment, int level) {
        return new EnchantmentModule.Constant(LegacyEnchantments.holder(enchantment), level);
    }

    /** Tinkers' persistent entity data, an attachment in Neo Tinkers', as the 1.20.1 capability */
    private static final Capability<slimeknights.tconstruct.library.tools.nbt.ModDataNBT> PERSISTENT_DATA = Capability.forEntity("tconstruct:persistent_data",
            slimeknights.tconstruct.library.tools.capability.PersistentDataCapability::getData);

    public static Capability<slimeknights.tconstruct.library.tools.nbt.ModDataNBT> persistentDataCapability() {
        return PERSISTENT_DATA;
    }

    /** {@code ProtectionModifierHook.getProtectionCap(living, capability)}: the capability was a LazyOptional on Forge. */
    public static double getProtectionCap(net.minecraft.world.entity.LivingEntity living,
                                          neotinkers.legacy.forge.common.util.LazyOptional<TinkerDataCapability.Holder> capability) {
        return slimeknights.tconstruct.library.modifiers.hook.armor.ProtectionModifierHook.getProtectionCap(living,
                capability == null ? null : capability.orElse(null));
    }

    /** {@code EnchantmentModule.builder(enchantment)}: Neo Tinkers' takes the holder. */
    public static slimeknights.tconstruct.library.modifiers.modules.build.EnchantmentModule.Builder enchantmentModuleBuilder(
            net.minecraft.world.item.enchantment.Enchantment enchantment) {
        return slimeknights.tconstruct.library.modifiers.modules.build.EnchantmentModule.builder(LegacyEnchantments.holder(enchantment));
    }

    /** {@code super.onBlockStartBreak(stack, pos, player)} on a Tinkers tool: Neo Tinkers' breaks blocks in the break event; false lets it run. */
    public static boolean onBlockStartBreak(slimeknights.tconstruct.library.tools.item.ModifiableItem item, net.minecraft.world.item.ItemStack stack,
                                            net.minecraft.core.BlockPos pos, net.minecraft.world.entity.player.Player player) {
        return false;
    }

    // Tinkers' network: 1.20.1 sent any message object, Neo Tinkers' sends payloads (its own packets are payloads)
    private static net.minecraft.network.protocol.common.custom.CustomPacketPayload payload(Object msg) {
        if (msg instanceof net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
            return payload;
        }
        throw new IllegalArgumentException("not a Neo Tinkers' packet: " + msg.getClass().getName());
    }

    public static void networkSendTo(slimeknights.tconstruct.common.network.TinkerNetwork network, Object msg, net.minecraft.server.level.ServerPlayer player) {
        network.sendTo(payload(msg), player);
    }

    public static void networkSendTo(slimeknights.tconstruct.common.network.TinkerNetwork network, Object msg, net.minecraft.world.entity.player.Player player) {
        network.sendTo(payload(msg), player);
    }

    public static void networkSendToServer(slimeknights.tconstruct.common.network.TinkerNetwork network, Object msg) {
        network.sendToServer(payload(msg));
    }

    public static void networkSendToClientsAround(slimeknights.tconstruct.common.network.TinkerNetwork network, Object msg,
                                                  net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) {
        network.sendToClientsAround(payload(msg), level, pos);
    }

    public static void networkSendToTrackingAndSelf(slimeknights.tconstruct.common.network.TinkerNetwork network, Object msg, net.minecraft.world.entity.Entity entity) {
        network.sendToTrackingAndSelf(payload(msg), entity);
    }

    public static void networkSendToTracking(slimeknights.tconstruct.common.network.TinkerNetwork network, Object msg, net.minecraft.world.entity.Entity entity) {
        network.sendToTracking(payload(msg), entity);
    }

    /** Tinkers 1.20.1 {@code AttributeModule.getUUID(name, slot)}: 1.21.1 modifiers use ids, legacy code still asks for the UUID */
    public static java.util.UUID attributeUuid(String name, net.minecraft.world.entity.EquipmentSlot slot) {
        return java.util.UUID.nameUUIDFromBytes((name + "." + slot.getName()).getBytes());
    }
}
