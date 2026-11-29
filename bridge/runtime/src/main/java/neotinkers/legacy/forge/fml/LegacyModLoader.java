package neotinkers.legacy.forge.fml;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.event.IModBusEvent;

/** Forge's {@code ModLoader.get().postEvent(e)}: NeoForge's ModLoader methods are static. */
public final class LegacyModLoader {
    private LegacyModLoader() {
    }

    public static ModLoader get() {
        return null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void postEvent(ModLoader ignored, Event event) {
        ModLoader.postEvent((Event & IModBusEvent) event);
    }
}
