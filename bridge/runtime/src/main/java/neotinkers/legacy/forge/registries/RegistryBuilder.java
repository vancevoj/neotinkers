package neotinkers.legacy.forge.registries;

import net.minecraft.resources.ResourceLocation;

/**
 * Forge's {@code RegistryBuilder} for an addon's own registry: collects the settings; {@link LegacyRegistries#createRegistry}
 * builds the NeoForge registry from them in {@code NewRegistryEvent}.
 */
public class RegistryBuilder<T> {
    ResourceLocation name;
    ResourceLocation defaultKey;
    boolean sync = true;
    int maxId = -1;

    public RegistryBuilder<T> setName(ResourceLocation name) {
        this.name = name;
        return this;
    }

    public RegistryBuilder<T> setDefaultKey(ResourceLocation key) {
        this.defaultKey = key;
        return this;
    }

    public RegistryBuilder<T> setMaxID(int max) {
        this.maxId = max;
        return this;
    }

    public RegistryBuilder<T> disableSync() {
        this.sync = false;
        return this;
    }

    /** NeoForge registries are not saved per world; nothing to disable */
    public RegistryBuilder<T> disableSaving() {
        return this;
    }

    public RegistryBuilder<T> disableOverrides() {
        return this;
    }

    public RegistryBuilder<T> allowModification() {
        return this;
    }

    public RegistryBuilder<T> hasTags() {
        return this;
    }
}
