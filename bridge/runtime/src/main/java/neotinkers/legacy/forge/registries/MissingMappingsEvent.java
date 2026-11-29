package neotinkers.legacy.forge.registries;

import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.Event;

import java.util.List;

/**
 * Forge's {@code MissingMappingsEvent}, fired for registry entries a world names that no longer exist. NeoForge 21 has
 * registry aliases instead and never fires it, so listeners for it are kept but never called.
 */
public class MissingMappingsEvent extends Event {
    public <T> List<Mapping<T>> getMappings(ResourceKey<?> registry, String namespace) {
        return List.of();
    }

    public <T> List<Mapping<T>> getAllMappings(ResourceKey<?> registry) {
        return List.of();
    }

    /** A missing entry; never created. */
    public static class Mapping<T> {
        public void remap(T target) {
        }

        public void ignore() {
        }

        public void warn() {
        }

        public void fail() {
        }
    }
}
