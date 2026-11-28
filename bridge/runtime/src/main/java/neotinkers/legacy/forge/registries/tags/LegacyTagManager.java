package neotinkers.legacy.forge.registries.tags;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import java.util.Iterator;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** An {@link ITagManager} over the tags of a vanilla or NeoForge registry. */
public final class LegacyTagManager<V> implements ITagManager<V> {
    private final ResourceKey<Registry<V>> key;
    private final Supplier<Registry<V>> registry;

    public LegacyTagManager(ResourceKey<Registry<V>> key, Supplier<Registry<V>> registry) {
        this.key = key;
        this.registry = registry;
    }

    @Override
    public ITag<V> getTag(TagKey<V> name) {
        return new LegacyTag<>(name, registry);
    }

    @Override
    public Optional<IReverseTag<V>> getReverseTag(V value) {
        Registry<V> r = registry.get();
        return r.getResourceKey(value).flatMap(r::getHolder).map(ReverseTag::new);
    }

    @Override
    public boolean isKnownTagName(TagKey<V> name) {
        return registry.get().getTag(name).isPresent();
    }

    @Override
    public Stream<ITag<V>> stream() {
        return getTagNames().map(this::getTag);
    }

    @Override
    public Stream<TagKey<V>> getTagNames() {
        return registry.get().getTagNames();
    }

    @Override
    public TagKey<V> createTagKey(ResourceLocation location) {
        return TagKey.create(key, location);
    }

    @Override
    public TagKey<V> createOptionalTagKey(ResourceLocation location, Set<? extends Supplier<V>> defaults) {
        return TagKey.create(key, location);
    }

    @Override
    public void addOptionalTagDefaults(TagKey<V> name, Set<? extends Supplier<V>> defaults) {
    }

    @Override
    public Iterator<ITag<V>> iterator() {
        return stream().iterator();
    }

    private record ReverseTag<V>(Holder<V> holder) implements IReverseTag<V> {
        @Override
        public Stream<TagKey<V>> getTagKeys() {
            return holder.tags();
        }

        @Override
        public boolean containsTag(TagKey<V> tag) {
            return holder.is(tag);
        }
    }
}
