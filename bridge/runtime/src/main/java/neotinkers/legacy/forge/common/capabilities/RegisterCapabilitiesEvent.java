package neotinkers.legacy.forge.common.capabilities;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

/**
 * Forge's {@code RegisterCapabilitiesEvent} (mod bus): mods registered their capability types. Capabilities need no
 * registration any more ({@link CapabilityManager} creates them on request), so {@link #register} does nothing; the
 * event is still delivered to every mod during NeoForge's own {@code RegisterCapabilitiesEvent}.
 */
public class RegisterCapabilitiesEvent extends Event implements IModBusEvent {
    public <T> void register(Class<T> type) {
    }
}
