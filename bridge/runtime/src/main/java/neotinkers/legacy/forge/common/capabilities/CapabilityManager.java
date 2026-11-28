package neotinkers.legacy.forge.common.capabilities;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Forge's {@code CapabilityManager}: one {@link Capability} per type name, created on first request. Tokens for the
 * handler types of {@link ForgeCapabilities} give those capabilities.
 */
public final class CapabilityManager {
    private static final Map<String, Capability<?>> CAPABILITIES = new ConcurrentHashMap<>();

    static {
        for (Capability<?> cap : new Capability<?>[] {ForgeCapabilities.ITEM_HANDLER, ForgeCapabilities.FLUID_HANDLER,
                ForgeCapabilities.FLUID_HANDLER_ITEM, ForgeCapabilities.ENERGY}) {
            CAPABILITIES.put(cap.getName(), cap);
        }
    }

    private CapabilityManager() {
    }

    @SuppressWarnings("unchecked")
    public static <T> Capability<T> get(CapabilityToken<T> type) {
        return (Capability<T>) CAPABILITIES.computeIfAbsent(type.getType(), Capability::of);
    }
}
