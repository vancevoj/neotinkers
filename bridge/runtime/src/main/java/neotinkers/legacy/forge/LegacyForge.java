package neotinkers.legacy.forge;

import neotinkers.legacy.forge.client.LegacyOverlays;
import neotinkers.legacy.forge.common.capabilities.LegacyCapabilities;
import neotinkers.legacy.forge.event.pump.ClientEventPumps;
import neotinkers.legacy.forge.event.pump.LegacyEventPumps;
import neotinkers.legacy.forge.network.LegacyChannels;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Sets up the Forge emulation of the legacy runtime: event pumps, the network channel payload and the client hooks.
 * Called once from the runtime mod constructor. Client classes are only touched when running on the client.
 */
public final class LegacyForge {
    private LegacyForge() {
    }

    public static void init(IEventBus modBus) {
        LegacyEventPumps.register();
        modBus.addListener(RegisterPayloadHandlersEvent.class, LegacyChannels::registerPayload);
        LegacyCapabilities.register(modBus);
        neotinkers.legacy.forge.common.crafting.LegacyConditions.register(modBus);
        if (FMLEnvironment.dist.isClient()) {
            ClientEventPumps.register();
            LegacyOverlays.register(modBus);
        }
    }
}
