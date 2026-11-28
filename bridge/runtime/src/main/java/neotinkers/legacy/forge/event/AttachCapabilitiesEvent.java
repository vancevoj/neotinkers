package neotinkers.legacy.forge.event;

import neotinkers.legacy.forge.common.capabilities.ICapabilityProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.Event;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Forge's {@code AttachCapabilitiesEvent<T>}: providers are attached to a new object. Forge filtered listeners by the
 * type argument ({@code AttachCapabilitiesEvent<Entity>}); NeoForge's bus has no generic events, so the runtime posts
 * the typed subclasses ({@link Entities}) and needs the translator to retarget each listener to the subclass of its
 * type argument. See {@code LegacyCapabilities#ATTACH_EVENTS} for when the runtime posts.
 */
public class AttachCapabilitiesEvent<T> extends Event {
    private final Class<T> type;
    private final T object;
    private final Map<ResourceLocation, ICapabilityProvider> caps = new LinkedHashMap<>();
    private final List<Runnable> listeners = new ArrayList<>();

    public AttachCapabilitiesEvent(Class<T> type, T object) {
        this.type = type;
        this.object = object;
    }

    public Type getGenericType() {
        return type;
    }

    public T getObject() {
        return object;
    }

    public void addCapability(ResourceLocation key, ICapabilityProvider cap) {
        if (caps.putIfAbsent(key, cap) != null) {
            throw new IllegalStateException("Duplicate capability key: " + key + " " + cap);
        }
    }

    public Map<ResourceLocation, ICapabilityProvider> getCapabilities() {
        return Collections.unmodifiableMap(caps);
    }

    /** Called when the object's capabilities are invalidated (the object is removed). */
    public void addListener(Runnable listener) {
        listeners.add(listener);
    }

    public List<Runnable> getListeners() {
        return Collections.unmodifiableList(listeners);
    }

    /** Posted for entities. */
    public static class Entities extends AttachCapabilitiesEvent<Entity> {
        public Entities(Entity entity) {
            super(Entity.class, entity);
        }
    }
}
