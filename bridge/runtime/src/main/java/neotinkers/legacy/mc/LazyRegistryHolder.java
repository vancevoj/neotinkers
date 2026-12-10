package neotinkers.legacy.mc;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * A holder for a registry value given as a 1.20.1 {@code Supplier} (often a lambda around a registry object), made while
 * mods load, before the value exists. It reaches the registered holder of the supplied value once that is registered,
 * where 1.21.1 APIs want a {@code Holder}.
 */
public final class LazyRegistryHolder<T> implements Holder<T> {
    private final Supplier<? extends T> supplier;
    private final Registry<T> registry;

    private LazyRegistryHolder(Supplier<? extends T> supplier, Registry<T> registry) {
        this.supplier = supplier;
        this.registry = registry;
    }

    /** The supplier itself when it already is a holder (a deferred holder), otherwise a lazy holder over it */
    @SuppressWarnings("unchecked")
    public static <T> Holder<T> of(Supplier<? extends T> supplier, Registry<T> registry) {
        if (supplier instanceof Holder<?> holder) {
            return (Holder<T>) holder;
        }
        return new LazyRegistryHolder<>(supplier, registry);
    }

    private Optional<Holder<T>> live() {
        try {
            T value = supplier.get();
            return value == null ? Optional.empty() : Optional.of(registry.wrapAsHolder(value));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    @Override
    public T value() {
        T value = supplier.get();
        if (value == null) {
            throw new IllegalStateException("a supplied " + registry.key().location() + " value is used before it exists");
        }
        return value;
    }

    @Override
    public boolean isBound() {
        return live().isPresent();
    }

    @Override
    public boolean is(ResourceLocation id) {
        return live().map(h -> h.is(id)).orElse(false);
    }

    @Override
    public boolean is(ResourceKey<T> key) {
        return live().map(h -> h.is(key)).orElse(false);
    }

    @Override
    public boolean is(Predicate<ResourceKey<T>> predicate) {
        return live().map(h -> h.is(predicate)).orElse(false);
    }

    @Override
    public boolean is(TagKey<T> tag) {
        return live().map(h -> h.is(tag)).orElse(false);
    }

    @Override
    public boolean is(Holder<T> other) {
        return live().map(h -> h.is(other)).orElse(false);
    }

    @Override
    public Stream<TagKey<T>> tags() {
        return live().map(Holder::tags).orElseGet(Stream::empty);
    }

    @Override
    public Either<ResourceKey<T>, T> unwrap() {
        return live().map(Holder::unwrap).orElseGet(() -> Either.right(value()));
    }

    @Override
    public Optional<ResourceKey<T>> unwrapKey() {
        return live().flatMap(Holder::unwrapKey);
    }

    @Override
    public Kind kind() {
        return live().map(Holder::kind).orElse(Kind.DIRECT);
    }

    @Override
    public boolean canSerializeIn(HolderOwner<T> owner) {
        return live().map(h -> h.canSerializeIn(owner)).orElse(true);
    }

    @Override
    public Holder<T> getDelegate() {
        return live().orElse(this);
    }

    @Override
    public String toString() {
        return "LazyRegistryHolder{" + registry.key().location() + "}";
    }
}
