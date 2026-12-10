package neotinkers.legacy.compat.epicfight;

import com.mojang.datafixers.util.Pair;
import neotinkers.legacy.LegacyRuntime;
import neotinkers.legacy.forge.common.capabilities.Capability;
import neotinkers.legacy.forge.common.util.LazyOptional;
import neotinkers.legacy.mc.LegacyAttributes;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import slimeknights.tconstruct.library.tools.item.IModifiable;
import yesman.epicfight.api.animation.types.AirSlashAnimation;
import yesman.epicfight.api.animation.types.ComboAttackAnimation;
import yesman.epicfight.api.animation.types.DashAttackAnimation;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.api.event.EpicFightEventHooks;
import yesman.epicfight.network.EpicFightNetworkManager;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.item.CapabilityItem;
import yesman.epicfight.world.capabilities.item.Style;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * Epic Fight 20.x (1.20.1) members that moved or changed in Epic Fight 21.17 (1.21.1), for Epic Fight Tinker Compat.
 * <ul>
 *   <li>Item capabilities: 1.20.1 attached a Forge capability to every Tinkers tool stack (AttachCapabilitiesEvent); 21.17 asks
 *       NeoForge's item capability. The addon's own provider builds the capability of a tool stack, here it answers the
 *       NeoForge capability for Neo Tinkers' tools, cached per stack until its tool data changes.</li>
 *   <li>Events 21.17 moved off the Forge bus (skill building, weapon presets, item renderers, armor textures) are posted to
 *       the addon from Epic Fight's registries and hooks ({@link EpicFightSkills}, {@link EpicFightLegacyClient}).</li>
 * </ul>
 */
public final class EpicFightLegacy {
    /** Epic Fight Tinker Compat's per stack capability provider (its AttachCapabilitiesEvent listener only builds this) */
    private static final String TINKER_PROVIDER = "com.minhhjjj.epicfighttinkercompat.tool.capabilities.TinkerWeaponCapabilityProvider";
    private static Capability<CapabilityItem> capabilityItem;
    private static final Map<ItemStack, Cached> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static Constructor<?> providerConstructor;
    private static Method providerGet;
    private static boolean providerMissing;
    private static final ThreadLocal<AttributeModifier> STASHED_MODIFIER = new ThreadLocal<>();

    private record Cached(Object toolData, int hash, CapabilityItem capability) {
    }

    private EpicFightLegacy() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(EventPriority.HIGHEST, RegisterCapabilitiesEvent.class, EpicFightLegacy::registerCapabilities);
        EpicFightSkills.init(modBus);
        // weapon presets: 21.17 posts them on its own hook, the addon listens for the 1.20.1 Forge event
        EpicFightEventHooks.Registry.WEAPON_CAPABILITY_PRESET.registerEvent(event ->
                ModLoader.postEvent(new WeaponCapabilityPresetRegistryEvent(event.getTypeEntry())));
        if (FMLEnvironment.dist.isClient()) {
            EpicFightLegacyClient.init(modBus);
        }
        LegacyRuntime.LOG.info("Neo Tinkers' legacy runtime: Epic Fight 21.17 support for 1.20.1 Epic Fight addons");
    }

    /** {@code EpicFightCapabilities.CAPABILITY_ITEM}: the Forge capability of 1.20.1, answered by 21.17's item capability */
    public static Capability<CapabilityItem> capabilityItem() {
        if (capabilityItem == null) {
            capabilityItem = Capability.forItem("yesman.epicfight.world.capabilities.item.CapabilityItem", EpicFightCapabilities.CAPABILITY_ITEM);
        }
        return capabilityItem;
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        if (!ModList.get().isLoaded("epicfighttinkercompat")) {
            return;
        }
        Item[] tools = BuiltInRegistries.ITEM.stream().filter(item -> item instanceof IModifiable).toArray(Item[]::new);
        event.registerItem(EpicFightCapabilities.CAPABILITY_ITEM, (stack, context) -> toolCapability(stack), tools);
        LegacyRuntime.LOG.info("Neo Tinkers' legacy runtime: Epic Fight weapon and armor capabilities for {} Tinkers items", tools.length);
    }

    /** The addon's capability of one tool stack, null when it has none (then Epic Fight's own provider answers) */
    static CapabilityItem toolCapability(ItemStack stack) {
        if (providerMissing || stack.isEmpty()) {
            return null;
        }
        Object toolData = stack.get(slimeknights.tconstruct.library.tools.nbt.ToolDataComponents.TOOL_DATA.get());
        int hash = toolData == null ? 0 : toolData.hashCode();
        Cached cached = CACHE.get(stack);
        if (cached != null && cached.toolData == toolData && cached.hash == hash) {
            return cached.capability;
        }
        CapabilityItem capability = null;
        try {
            if (providerConstructor == null) {
                Class<?> type = Class.forName(TINKER_PROVIDER, true, EpicFightLegacy.class.getClassLoader());
                providerConstructor = type.getConstructor(String.class, ItemStack.class);
                providerGet = type.getMethod("getCapability", Capability.class, net.minecraft.core.Direction.class);
            }
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            Object provider = providerConstructor.newInstance(id.getPath(), stack);
            if (providerGet.invoke(provider, capabilityItem(), null) instanceof LazyOptional<?> optional) {
                capability = (CapabilityItem) optional.resolve().orElse(null);
            }
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            providerMissing = true;
            LegacyRuntime.LOG.warn("Neo Tinkers' legacy runtime: Epic Fight Tinker Compat has no {}, Tinkers tools keep Epic Fight's defaults", TINKER_PROVIDER);
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LegacyRuntime.LOG.debug("Neo Tinkers' legacy runtime: no Epic Fight capability for {}", stack, e);
        }
        CACHE.put(stack, new Cached(toolData, hash, capability));
        return capability;
    }

    /** {@code EpicFightCapabilities.getItemStackCapabilityOr(stack, fallback)} */
    public static CapabilityItem getItemStackCapabilityOr(ItemStack stack, CapabilityItem fallback) {
        Optional<CapabilityItem> capability = EpicFightCapabilities.getItemCapability(stack);
        return capability == null ? fallback : capability.orElse(fallback);
    }

    /** {@code EpicFightNetworkManager.sendToServer(packet)}: every 21.17 packet is a NeoForge payload */
    public static void sendToServer(Object packet) {
        if (packet instanceof CustomPacketPayload payload) {
            EpicFightNetworkManager.sendToServer(payload);
        } else {
            throw new IllegalArgumentException("Not an Epic Fight 21.17 packet: " + packet);
        }
    }

    /** {@code EpicFightNetworkManager.sendToAll(packet, more...)} */
    public static void sendToAll(Object packet, Object[] more) {
        if (!(packet instanceof CustomPacketPayload payload)) {
            throw new IllegalArgumentException("Not an Epic Fight 21.17 packet: " + packet);
        }
        CustomPacketPayload[] rest = new CustomPacketPayload[more == null ? 0 : more.length];
        for (int i = 0; i < rest.length; i++) {
            rest[i] = (CustomPacketPayload) more[i];
        }
        EpicFightNetworkManager.sendToAll(payload, rest);
    }

    /** {@code StaticAnimation.isBasicAttackAnimation()}: true for combo (the old basic), dash and air slash attacks */
    public static boolean isBasicAttackAnimation(StaticAnimation animation) {
        return animation instanceof ComboAttackAnimation || animation instanceof DashAttackAnimation || animation instanceof AirSlashAnimation;
    }

    /** Super constructor argument of a 1.20.1 crossbow capability: its builder is a ranged weapon builder on 21.17 */
    public static yesman.epicfight.world.capabilities.item.RangedWeaponCapability.Builder rangedBuilder(CapabilityItem.Builder<?> builder) {
        return (yesman.epicfight.world.capabilities.item.RangedWeaponCapability.Builder) builder;
    }

    /** {@code new ReboundAnimation(repeat, accessor, ...)}: 21.17 rebound animations have no repeat flag */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static yesman.epicfight.api.animation.types.ReboundAnimation reboundAnimation(boolean repeat, yesman.epicfight.api.animation.AnimationManager.AnimationAccessor accessor,
                                                                                       String a, String b, String c, String d, yesman.epicfight.api.asset.AssetAccessor armature) {
        return new yesman.epicfight.api.animation.types.ReboundAnimation(accessor, a, b, c, d, armature);
    }

    /* Style attributes: a pair of attribute and modifier on 1.20.1, a holder and a modifier on 21.17 */

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static CapabilityItem.Builder addStyleAttibutes(CapabilityItem.Builder builder, Style style, Pair pair) {
        return (CapabilityItem.Builder) builder.addStyleAttibutes(style, pairAttribute(pair), pairModifier(pair));
    }

    @SuppressWarnings("unchecked")
    public static Holder<Attribute> pairAttribute(Pair<?, ?> pair) {
        Object first = pair.getFirst();
        return first instanceof Holder<?> holder ? (Holder<Attribute>) holder : LegacyAttributes.holder((Attribute) first);
    }

    public static AttributeModifier pairModifier(Pair<?, ?> pair) {
        return (AttributeModifier) pair.getSecond();
    }

    /** Override bridge: the modifier argument of the 21.17 method, read back by {@link #pairWithStashedModifier} */
    public static void stashModifier(AttributeModifier modifier) {
        STASHED_MODIFIER.set(modifier);
    }

    public static Pair<Attribute, AttributeModifier> pairWithStashedModifier(Holder<Attribute> attribute) {
        return Pair.of(attribute.value(), STASHED_MODIFIER.get());
    }
}
