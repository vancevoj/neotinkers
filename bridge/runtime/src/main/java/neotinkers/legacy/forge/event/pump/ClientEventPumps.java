package neotinkers.legacy.forge.event.pump;

import neotinkers.legacy.forge.event.TickEvent;
import neotinkers.legacy.forge.event.TickEvent.Phase;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client only pumps: client tick and render tick ({@link TickEvent.ClientTickEvent}, {@link TickEvent.RenderTickEvent}). */
public final class ClientEventPumps {
    private ClientEventPumps() {
    }

    public static void register() {
        IEventBus bus = NeoForge.EVENT_BUS;
        // recipes the server sent, decoded by 1.20.1 serializers: real ids into their fields
        bus.addListener(EventPriority.NORMAL, false, net.neoforged.neoforge.client.event.RecipesUpdatedEvent.class,
                e -> neotinkers.legacy.mc.LegacyRecipeCodecs.fixIds(e.getRecipeManager()));
        bus.addListener(EventPriority.NORMAL, false, ClientTickEvent.Pre.class, e -> bus.post(new TickEvent.ClientTickEvent(Phase.START)));
        bus.addListener(EventPriority.NORMAL, false, ClientTickEvent.Post.class, e -> bus.post(new TickEvent.ClientTickEvent(Phase.END)));
        bus.addListener(EventPriority.NORMAL, false, RenderFrameEvent.Pre.class,
                e -> bus.post(new TickEvent.RenderTickEvent(Phase.START, e.getPartialTick().getGameTimeDeltaPartialTick(true))));
        bus.addListener(EventPriority.NORMAL, false, RenderFrameEvent.Post.class,
                e -> bus.post(new TickEvent.RenderTickEvent(Phase.END, e.getPartialTick().getGameTimeDeltaPartialTick(true))));
    }
}
