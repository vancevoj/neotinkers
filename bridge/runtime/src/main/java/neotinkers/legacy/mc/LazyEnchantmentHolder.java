package neotinkers.legacy.mc;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * An enchantment holder made while mods load, before any world (and so any enchantment) exists: 1.20.1 code builds
 * Tinkers modules from enchantment constants at that time. It answers by its key and reaches the world's enchantment
 * once one is loaded, the way {@code DeferredHolder} does for static registries.
 */
public final class LazyEnchantmentHolder implements Holder<Enchantment> {
    private final ResourceKey<Enchantment> key;

    public LazyEnchantmentHolder(ResourceKey<Enchantment> key) {
        this.key = key;
    }

    private Optional<Holder.Reference<Enchantment>> live() {
        RegistryAccess access = LegacyContext.live();
        Registry<Enchantment> registry = access == null ? null : access.registry(Registries.ENCHANTMENT).orElse(null);
        return registry == null ? Optional.empty() : registry.getHolder(key);
    }

    @Override
    public Enchantment value() {
        return live().orElseThrow(() -> new IllegalStateException("enchantment " + key.location() + " is used before a world is loaded")).value();
    }

    @Override
    public boolean isBound() {
        return live().isPresent();
    }

    @Override
    public boolean is(ResourceLocation id) {
        return key.location().equals(id);
    }

    @Override
    public boolean is(ResourceKey<Enchantment> other) {
        return key == other || key.equals(other);
    }

    @Override
    public boolean is(Predicate<ResourceKey<Enchantment>> predicate) {
        return predicate.test(key);
    }

    @Override
    public boolean is(TagKey<Enchantment> tag) {
        return live().map(h -> h.is(tag)).orElse(false);
    }

    @Override
    public boolean is(Holder<Enchantment> other) {
        return other.is(key);
    }

    @Override
    public Stream<TagKey<Enchantment>> tags() {
        return live().map(Holder::tags).orElseGet(Stream::empty);
    }

    @Override
    public Either<ResourceKey<Enchantment>, Enchantment> unwrap() {
        return Either.left(key);
    }

    @Override
    public Optional<ResourceKey<Enchantment>> unwrapKey() {
        return Optional.of(key);
    }

    @Override
    public Kind kind() {
        return Kind.REFERENCE;
    }

    @Override
    public boolean canSerializeIn(HolderOwner<Enchantment> owner) {
        return live().map(h -> h.canSerializeIn(owner)).orElse(true);
    }

    /** NeoForge compares holders through their delegate: once a world is loaded that is the world's holder. */
    @Override
    public Holder<Enchantment> getDelegate() {
        return live().<Holder<Enchantment>>map(h -> h).orElse(this);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof LazyEnchantmentHolder other && key.equals(other.key);
    }

    @Override
    public int hashCode() {
        return key.hashCode();
    }

    @Override
    public String toString() {
        return "LazyEnchantmentHolder{" + key.location() + "}";
    }
}
