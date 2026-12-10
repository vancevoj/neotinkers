package neotinkers.legacy.forge.common.capabilities;

import neotinkers.legacy.LegacyRuntime;
import neotinkers.legacy.forge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Targets of the rewritten Forge {@code getCapability} calls on entities, item stacks and block entities, and the
 * bridge from NeoForge's capability system to Forge style {@code getCapability} overrides in addon block entities.
 * <p>
 * A lookup answers, in order: the capability's entity resolver ({@link Capability#forEntity}), providers attached by
 * addons (entities, only while {@link #ATTACH_EVENTS} is on), then the NeoForge capability the legacy one maps to.
 * <p>
 * {@link #ATTACH_EVENTS}: posting {@code AttachCapabilitiesEvent} is only safe once the translator retargets each
 * listener to the event subclass of its type argument (Forge filtered by the generic type, NeoForge cannot); until
 * then a listener for item stacks would receive entities. It is off unless the system property
 * {@code neotinkers.legacy.attachCapabilityEvents} is {@code true}.
 */
public final class LegacyCapabilities {
    public static final boolean ATTACH_EVENTS = Boolean.getBoolean("neotinkers.legacy.attachCapabilityEvents");

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, LegacyRuntime.MOD_ID);
    private static final Supplier<AttachmentType<CapabilityStore>> STORE = ATTACHMENTS.register("capabilities",
            () -> AttachmentType.builder(CapabilityStore::new).serialize(new CapabilityStore.Serializer()).build());

    /** The Forge capabilities a block entity override can answer through NeoForge. */
    private static final List<Capability<?>> BLOCK_CAPABILITIES = List.of(ForgeCapabilities.ITEM_HANDLER, ForgeCapabilities.FLUID_HANDLER,
            ForgeCapabilities.ENERGY);
    private static final MethodType LEGACY_GET = MethodType.methodType(LazyOptional.class, Capability.class, Direction.class);
    /** The addon's Forge style {@code getCapability(Capability, Direction)} of a block entity class, or null. */
    private static final ClassValue<Optional<MethodHandle>> LEGACY_OVERRIDE = new ClassValue<>() {
        @Override
        protected Optional<MethodHandle> computeValue(Class<?> type) {
            try {
                return Optional.of(MethodHandles.publicLookup().findVirtual(type, "getCapability", LEGACY_GET));
            } catch (NoSuchMethodException | IllegalAccessException e) {
                return Optional.empty();
            }
        }
    };
    /** The Forge capabilities an entity override can answer through NeoForge (sided entity capabilities). */
    private static final List<Capability<?>> ENTITY_CAPABILITIES = List.of(ForgeCapabilities.ITEM_HANDLER, ForgeCapabilities.FLUID_HANDLER,
            ForgeCapabilities.ENERGY);
    /** Guards against a block entity override that asks the level for its own capability. */
    private static final ThreadLocal<Boolean> IN_OVERRIDE = ThreadLocal.withInitial(() -> false);

    private LegacyCapabilities() {
    }

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        modBus.addListener(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent.class, LegacyCapabilities::registerCapabilities);
    }

    /* Entities */

    public static <T> LazyOptional<T> getCapability(Entity entity, Capability<T> cap) {
        return getCapability(entity, cap, null);
    }

    public static <T> LazyOptional<T> getCapability(Entity entity, Capability<T> cap, @Nullable Direction side) {
        if (cap.entityResolver != null) {
            return LazyOptional.ofNullable(cap.entityResolver.apply(entity));
        }
        if (ATTACH_EVENTS) {
            LazyOptional<T> attached = entity.getData(STORE).get(cap, side);
            if (attached.isPresent()) {
                return attached;
            }
        }
        if (side == null && cap.entity != null) {
            return LazyOptional.ofNullable(entity.getCapability(cap.entity));
        }
        return cap.entitySided == null ? LazyOptional.empty() : LazyOptional.ofNullable(entity.getCapability(cap.entitySided, side));
    }

    /* Item stacks */

    public static <T> LazyOptional<T> getCapability(ItemStack stack, Capability<T> cap) {
        return cap.item == null ? LazyOptional.empty() : LazyOptional.ofNullable(stack.getCapability(cap.item));
    }

    public static <T> LazyOptional<T> getCapability(ItemStack stack, Capability<T> cap, @Nullable Direction side) {
        return getCapability(stack, cap);
    }

    /* Block entities */

    public static <T> LazyOptional<T> getCapability(BlockEntity blockEntity, Capability<T> cap) {
        return getCapability(blockEntity, cap, null);
    }

    /** A block entity's capability as other code asks for it: through the level, which includes addon overrides. */
    public static <T> LazyOptional<T> getCapability(BlockEntity blockEntity, Capability<T> cap, @Nullable Direction side) {
        Level level = blockEntity.getLevel();
        if (cap.block == null || level == null) {
            return LazyOptional.empty();
        }
        return LazyOptional.ofNullable(level.getCapability(cap.block, blockEntity.getBlockPos(), blockEntity.getBlockState(), blockEntity, side));
    }

    /**
     * Forge's {@code BlockEntity.getCapability} default body, for {@code super.getCapability(...)} calls in addon
     * overrides: nothing beyond what the override itself provides.
     */
    public static <T> LazyOptional<T> superGetCapability(BlockEntity blockEntity, Capability<T> cap, @Nullable Direction side) {
        return LazyOptional.empty();
    }

    /* NeoForge registration */

    private static void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        RegisterCapabilitiesEvent legacy = new RegisterCapabilitiesEvent();
        ModList.get().forEachModContainer((id, container) -> container.acceptEvent(legacy));
        for (BlockEntityType<?> type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
            for (Capability<?> cap : BLOCK_CAPABILITIES) {
                registerOverride(event, type, cap);
            }
        }
        // entities of addons answer through their Forge style override too (Tinkers Golem's slime golem tank); for an entity
        // class without one the provider gives nothing, so other providers of the type are unaffected
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            for (Capability<?> cap : ENTITY_CAPABILITIES) {
                if (cap.entitySided != null) {
                    registerEntityOverride(event, type, cap);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T, E extends Entity> void registerEntityOverride(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event,
                                                                     EntityType<?> type, Capability<T> cap) {
        event.registerEntity(cap.entitySided, (EntityType<E>) type, (entity, side) -> fromEntityOverride(entity, cap, side));
    }

    /** The value of an addon entity's Forge style override, or null when it has none or answers empty. */
    @Nullable
    @SuppressWarnings("unchecked")
    private static <T> T fromEntityOverride(Entity entity, Capability<T> cap, @Nullable Direction side) {
        MethodHandle override = LEGACY_OVERRIDE.get(entity.getClass()).orElse(null);
        if (override == null || IN_OVERRIDE.get()) {
            return null;
        }
        IN_OVERRIDE.set(true);
        try {
            return ((LazyOptional<T>) override.invoke(entity, cap, side)).resolve().orElse(null);
        } catch (Throwable t) {
            LegacyRuntime.LOG.error("Capability override of {} failed", entity.getClass().getName(), t);
            return null;
        } finally {
            IN_OVERRIDE.set(false);
        }
    }

    /** {@code super.getCapability(cap, side)} from an entity override: the entity classes above have no Forge override any more */
    public static <T> LazyOptional<T> superGetCapability(Entity entity, Capability<T> cap, @Nullable Direction side) {
        return LazyOptional.empty();
    }

    @SuppressWarnings("unchecked")
    private static <T, B extends BlockEntity> void registerOverride(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event,
                                                                    BlockEntityType<?> type, Capability<T> cap) {
        event.registerBlockEntity(cap.block, (BlockEntityType<B>) type, (blockEntity, side) -> fromOverride(blockEntity, cap, side));
    }

    /** The value of an addon block entity's Forge style override, or null when it has none or answers empty. */
    @Nullable
    @SuppressWarnings("unchecked")
    private static <T> T fromOverride(BlockEntity blockEntity, Capability<T> cap, @Nullable Direction side) {
        MethodHandle override = LEGACY_OVERRIDE.get(blockEntity.getClass()).orElse(null);
        if (override == null || IN_OVERRIDE.get()) {
            return null;
        }
        IN_OVERRIDE.set(true);
        try {
            return ((LazyOptional<T>) override.invoke(blockEntity, cap, side)).resolve().orElse(null);
        } catch (Throwable t) {
            LegacyRuntime.LOG.error("Capability override of {} failed", blockEntity.getClass().getName(), t);
            return null;
        } finally {
            IN_OVERRIDE.set(false);
        }
    }

    /** The legacy capability matching a NeoForge item capability (Forge's own ones), or one that nothing provides */
    @SuppressWarnings("unchecked")
    public static <T> Capability<T> fromItem(ItemCapability<T, ?> cap) {
        for (Capability<?> c : java.util.List.of(ForgeCapabilities.ITEM_HANDLER, ForgeCapabilities.FLUID_HANDLER_ITEM, ForgeCapabilities.ENERGY)) {
            if (c.item == cap) {
                return (Capability<T>) c;
            }
        }
        return Capability.of(cap.name().toString());
    }

    /** A 1.20.1 capability answer as the value 1.21.1 hands out (null when absent) */
    public static Object value(LazyOptional<?> optional) {
        return optional == null ? null : optional.resolve().orElse(null);
    }
}
