package neotinkers.legacy.forge.registries;

import com.mojang.serialization.Codec;
import neotinkers.legacy.forge.registries.tags.ITagManager;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Forge's {@code net.minecraftforge.registries.IForgeRegistry}. NeoForge uses the vanilla {@link Registry} directly;
 * the instances in {@link ForgeRegistries} are {@link LegacyRegistry} views over those registries.
 */
public interface IForgeRegistry<V> extends Iterable<V> {
    ResourceKey<Registry<V>> getRegistryKey();

    ResourceLocation getRegistryName();

    /** Registers under the namespace of the mod FML has active. Only valid while the registry is open (RegisterEvent). */
    void register(String key, V value);

    /** Only valid while the registry is open (during its RegisterEvent). */
    void register(ResourceLocation key, V value);

    boolean containsKey(ResourceLocation key);

    boolean containsValue(V value);

    boolean isEmpty();

    @Nullable
    V getValue(ResourceLocation key);

    @Nullable
    ResourceLocation getKey(V value);

    @Nullable
    ResourceLocation getDefaultKey();

    Optional<ResourceKey<V>> getResourceKey(V value);

    Set<ResourceLocation> getKeys();

    Collection<V> getValues();

    Set<Map.Entry<ResourceKey<V>, V>> getEntries();

    Codec<V> getCodec();

    Optional<Holder<V>> getHolder(ResourceKey<V> key);

    Optional<Holder<V>> getHolder(ResourceLocation location);

    Optional<Holder<V>> getHolder(V value);

    ITagManager<V> tags();

    Holder.Reference<V> getDelegateOrThrow(ResourceLocation location);

    Holder.Reference<V> getDelegateOrThrow(ResourceKey<V> key);

    Holder.Reference<V> getDelegateOrThrow(V value);

    Optional<Holder.Reference<V>> getDelegate(ResourceKey<V> key);

    Optional<Holder.Reference<V>> getDelegate(ResourceLocation key);

    Optional<Holder.Reference<V>> getDelegate(V value);
}
