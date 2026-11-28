package neotinkers.legacy.forge.registries.tags;

import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;

import java.util.Optional;
import java.util.stream.Stream;

/** Forge's {@code net.minecraftforge.registries.tags.ITag}: the current contents of one tag. See {@link LegacyTag}. */
public interface ITag<V> extends Iterable<V> {
    TagKey<V> getKey();

    boolean contains(V value);

    boolean isEmpty();

    Stream<V> stream();

    Optional<V> getRandomElement(RandomSource random);

    boolean isBound();
}
