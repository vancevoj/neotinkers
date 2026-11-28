package neotinkers.legacy.forge.registries.tags;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Forge's {@code net.minecraftforge.registries.tags.ITagManager}: tag access for one registry. Implemented by
 * {@link LegacyTagManager} over the vanilla registry tags.
 */
public interface ITagManager<V> extends Iterable<ITag<V>> {
    ITag<V> getTag(TagKey<V> name);

    Optional<IReverseTag<V>> getReverseTag(V value);

    boolean isKnownTagName(TagKey<V> name);

    Stream<ITag<V>> stream();

    Stream<TagKey<V>> getTagNames();

    TagKey<V> createTagKey(ResourceLocation location);

    /** Forge's optional tag defaults have no vanilla equivalent: the defaults are ignored, an unknown tag is empty. */
    TagKey<V> createOptionalTagKey(ResourceLocation location, Set<? extends Supplier<V>> defaults);

    /** Ignored, see {@link #createOptionalTagKey}. */
    void addOptionalTagDefaults(TagKey<V> name, Set<? extends Supplier<V>> defaults);
}
