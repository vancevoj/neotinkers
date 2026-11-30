package neotinkers.legacy.forge.registries;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NewRegistryEvent;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.Nullable;

/**
 * Targets of the rewritten {@code DeferredRegister} and {@code RegistryObject} calls that have no direct NeoForge
 * twin. {@code RegistryObject} is NeoForge's {@link DeferredHolder}; {@code DeferredRegister} is NeoForge's own.
 */
public final class LegacyRegistries {
    private LegacyRegistries() {
    }

    /** {@code DeferredRegister.create(IForgeRegistry, String)}. */
    public static <T> DeferredRegister<T> createRegister(IForgeRegistry<T> registry, String modId) {
        return DeferredRegister.create(registry.getRegistryKey(), modId);
    }

    /** {@code RegistryObject.ifPresent(Consumer)}. */
    @SuppressWarnings("unchecked")
    public static <T> void ifPresent(DeferredHolder<?, ?> holder, Consumer<? super T> action) {
        if (holder.isBound()) {
            action.accept((T) holder.get());
        }
    }

    /** {@code RegistryObject.orElse(Object)}. */
    public static Object orElse(DeferredHolder<?, ?> holder, Object other) {
        return holder.isBound() ? holder.get() : other;
    }

    /** {@code RegistryObject.getHolder()}: the holder itself once the entry is registered. */
    public static Optional<Holder<?>> getHolder(DeferredHolder<?, ?> holder) {
        return holder.isBound() ? Optional.of(holder) : Optional.empty();
    }

    /** {@code RegistryObject.create(ResourceLocation, IForgeRegistry)}. */
    public static <T, U extends T> DeferredHolder<T, U> createObject(ResourceLocation name, IForgeRegistry<T> registry) {
        return DeferredHolder.create(registry.getRegistryKey(), name);
    }

    /** Forge's {@code NewRegistryEvent.create(builder, onFill)}: a NeoForge registry with the builder's settings */
    public static <T> Supplier<IForgeRegistry<T>> createRegistry(NewRegistryEvent event, RegistryBuilder<T> legacy, @Nullable Consumer<IForgeRegistry<T>> onFill) {
        ResourceKey<Registry<T>> key = ResourceKey.createRegistryKey(legacy.name);
        net.neoforged.neoforge.registries.RegistryBuilder<T> builder = new net.neoforged.neoforge.registries.RegistryBuilder<>(key);
        if (legacy.defaultKey != null) {
            builder.defaultKey(legacy.defaultKey);
        }
        builder.sync(legacy.sync);
        if (legacy.maxId > 0) {
            builder.maxId(legacy.maxId);
        }
        Registry<T> registry = event.create(builder);
        IForgeRegistry<T> wrapped = new LegacyRegistry<>(key, () -> registry);
        if (onFill != null) {
            onFill.accept(wrapped);
        }
        return () -> wrapped;
    }

    public static <T> Supplier<IForgeRegistry<T>> createRegistry(NewRegistryEvent event, RegistryBuilder<T> legacy) {
        return createRegistry(event, legacy, null);
    }

    /**
     * {@code DeferredRegister.register(name, supplier)}. Global loot modifier serializers were Codecs on Forge and are
     * MapCodecs in NeoForge 21 (the registry type changed, the legacy suppliers still give Codecs): those are converted.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static DeferredHolder register(DeferredRegister register, String name, java.util.function.Supplier supplier) {
        if (register.getRegistryKey() == net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS) {
            java.util.function.Supplier legacy = supplier;
            supplier = () -> {
                Object value = legacy.get();
                return value instanceof com.mojang.serialization.Codec<?> codec && !(value instanceof com.mojang.serialization.MapCodec<?>)
                        ? neotinkers.legacy.mc.LegacyRecipeCodecs.mapCodec(codec) : value;
            };
        }
        return register.register(name, supplier);
    }

    /** {@code RegistryObject.orElseGet(supplier)} */
    public static Object orElseGet(net.neoforged.neoforge.registries.DeferredHolder<?, ?> holder, java.util.function.Supplier<?> other) {
        return holder.isBound() ? holder.get() : other.get();
    }
}
