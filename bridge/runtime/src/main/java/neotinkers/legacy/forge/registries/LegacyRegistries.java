package neotinkers.legacy.forge.registries;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Optional;
import java.util.function.Consumer;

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
}
