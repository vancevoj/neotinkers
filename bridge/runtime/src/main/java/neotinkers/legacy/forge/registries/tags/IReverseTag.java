package neotinkers.legacy.forge.registries.tags;

import net.minecraft.tags.TagKey;

import java.util.stream.Stream;

/** Forge's {@code net.minecraftforge.registries.tags.IReverseTag}: the tags one registry entry is in. */
public interface IReverseTag<V> {
    Stream<TagKey<V>> getTagKeys();

    boolean containsTag(TagKey<V> key);
}
