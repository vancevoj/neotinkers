package neotinkers.legacy.forge.registries.tags;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;

import java.util.Collections;
import java.util.Iterator;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * An {@link ITag} over the vanilla tag of a registry. Reads the registry on every call, so it follows tag reloads
 * like Forge's tag objects did.
 */
final class LegacyTag<V> implements ITag<V> {
    private final TagKey<V> key;
    private final Supplier<Registry<V>> registry;

    LegacyTag(TagKey<V> key, Supplier<Registry<V>> registry) {
        this.key = key;
        this.registry = registry;
    }

    private Optional<HolderSet.Named<V>> set() {
        return registry.get().getTag(key);
    }

    @Override
    public TagKey<V> getKey() {
        return key;
    }

    @Override
    public boolean contains(V value) {
        Registry<V> r = registry.get();
        return r.getResourceKey(value).flatMap(r::getHolder).map(h -> h.is(key)).orElse(false);
    }

    @Override
    public boolean isEmpty() {
        return set().map(s -> s.size() == 0).orElse(true);
    }

    @Override
    public Stream<V> stream() {
        return set().map(s -> s.stream().map(Holder::value)).orElseGet(Stream::empty);
    }

    @Override
    public Optional<V> getRandomElement(RandomSource random) {
        return set().flatMap(s -> s.getRandomElement(random)).map(Holder::value);
    }

    @Override
    public boolean isBound() {
        return set().isPresent();
    }

    @Override
    public Iterator<V> iterator() {
        return set().map(s -> s.stream().map(Holder::value).iterator()).orElse(Collections.emptyIterator());
    }

    @Override
    public String toString() {
        return "LegacyTag[" + key.location() + "]";
    }
}
