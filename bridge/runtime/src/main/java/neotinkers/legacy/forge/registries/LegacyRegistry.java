package neotinkers.legacy.forge.registries;

import com.mojang.serialization.Codec;
import neotinkers.legacy.forge.registries.tags.ITagManager;
import neotinkers.legacy.forge.registries.tags.LegacyTagManager;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModLoadingContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * An {@link IForgeRegistry} view over a vanilla or NeoForge {@link Registry}. The registry is looked up on every call,
 * so data driven registries (enchantments, biomes) always answer from the registry access of the running game.
 */
public final class LegacyRegistry<V> implements IForgeRegistry<V> {
    private final ResourceKey<Registry<V>> key;
    private final Supplier<Registry<V>> registry;
    private final LegacyTagManager<V> tags;

    public LegacyRegistry(ResourceKey<Registry<V>> key, Supplier<Registry<V>> registry) {
        this.key = key;
        this.registry = registry;
        this.tags = new LegacyTagManager<>(key, registry);
    }

    /** The backing registry. */
    public Registry<V> registry() {
        return registry.get();
    }

    @Override
    public ResourceKey<Registry<V>> getRegistryKey() {
        return key;
    }

    @Override
    public ResourceLocation getRegistryName() {
        return key.location();
    }

    @Override
    public void register(String name, V value) {
        register(ResourceLocation.fromNamespaceAndPath(ModLoadingContext.get().getActiveNamespace(), name), value);
    }

    @Override
    public void register(ResourceLocation name, V value) {
        Registry.register(registry(), name, value);
    }

    @Override
    public boolean containsKey(ResourceLocation name) {
        return registry().containsKey(name);
    }

    @Override
    public boolean containsValue(V value) {
        return registry().getResourceKey(value).isPresent();
    }

    @Override
    public boolean isEmpty() {
        return registry().size() == 0;
    }

    @Override
    @Nullable
    public V getValue(ResourceLocation name) {
        return registry().get(name);
    }

    @Override
    @Nullable
    public ResourceLocation getKey(V value) {
        return registry().getKey(value);
    }

    @Override
    @Nullable
    public ResourceLocation getDefaultKey() {
        return registry() instanceof DefaultedRegistry<V> d ? d.getDefaultKey() : null;
    }

    @Override
    public Optional<ResourceKey<V>> getResourceKey(V value) {
        return registry().getResourceKey(value);
    }

    @Override
    public Set<ResourceLocation> getKeys() {
        return Collections.unmodifiableSet(registry().keySet());
    }

    @Override
    public Collection<V> getValues() {
        Collection<V> values = new ArrayList<>(registry().size());
        registry().forEach(values::add);
        return Collections.unmodifiableCollection(values);
    }

    @Override
    public Set<Map.Entry<ResourceKey<V>, V>> getEntries() {
        return Collections.unmodifiableSet(registry().entrySet());
    }

    @Override
    public Codec<V> getCodec() {
        return registry().byNameCodec();
    }

    @Override
    public Optional<Holder<V>> getHolder(ResourceKey<V> entry) {
        return registry().getHolder(entry).map(h -> h);
    }

    @Override
    public Optional<Holder<V>> getHolder(ResourceLocation location) {
        return getHolder(ResourceKey.create(key, location));
    }

    @Override
    public Optional<Holder<V>> getHolder(V value) {
        return getDelegate(value).map(h -> h);
    }

    @Override
    public ITagManager<V> tags() {
        return tags;
    }

    @Override
    public Holder.Reference<V> getDelegateOrThrow(ResourceLocation location) {
        return registry().getHolderOrThrow(ResourceKey.create(key, location));
    }

    @Override
    public Holder.Reference<V> getDelegateOrThrow(ResourceKey<V> entry) {
        return registry().getHolderOrThrow(entry);
    }

    @Override
    public Holder.Reference<V> getDelegateOrThrow(V value) {
        return getDelegate(value).orElseThrow(() -> new IllegalArgumentException(value + " is not registered in " + key.location()));
    }

    @Override
    public Optional<Holder.Reference<V>> getDelegate(ResourceKey<V> entry) {
        return registry().getHolder(entry);
    }

    @Override
    public Optional<Holder.Reference<V>> getDelegate(ResourceLocation location) {
        return getDelegate(ResourceKey.create(key, location));
    }

    @Override
    public Optional<Holder.Reference<V>> getDelegate(V value) {
        return registry().getResourceKey(value).flatMap(registry()::getHolder);
    }

    @Override
    public Iterator<V> iterator() {
        return registry().iterator();
    }

    @Override
    public String toString() {
        return "LegacyRegistry[" + key.location() + "]";
    }
}
