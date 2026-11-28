package neotinkers.legacy.forge.network;

import neotinkers.legacy.forge.network.simple.SimpleChannel;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * All legacy simple channels, by name, and the registration of the {@link LegacyPayload} that carries them. Addons
 * create channels whenever they like (static initializers, constructors, setup events); only the payload itself has
 * to be registered in {@link RegisterPayloadHandlersEvent}. The payload is optional, so a client or server without the
 * runtime can still connect (nothing is sent to it), and handled on the network thread like Forge did, with
 * {@code consumerMainThread} handlers moved to the main thread.
 */
public final class LegacyChannels {
    private static final Map<ResourceLocation, SimpleChannel> CHANNELS = new ConcurrentHashMap<>();
    /** Placeholder for messages of channels this side does not know; they are dropped. */
    static final SimpleChannel UNKNOWN = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("neotinkers_legacy", "unknown"));

    private LegacyChannels() {
    }

    static SimpleChannel create(ResourceLocation name, String version) {
        SimpleChannel channel = new SimpleChannel(name);
        if (CHANNELS.putIfAbsent(name, channel) != null) {
            throw new IllegalArgumentException("Network channel " + name + " is already registered");
        }
        return channel;
    }

    @Nullable
    public static SimpleChannel get(ResourceLocation name) {
        return CHANNELS.get(name);
    }

    /** Mod bus listener of the runtime. */
    public static void registerPayload(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().executesOn(HandlerThread.NETWORK)
                .playBidirectional(LegacyPayload.TYPE, LegacyPayload.CODEC, LegacyChannels::handle);
    }

    private static void handle(LegacyPayload payload, IPayloadContext context) {
        if (payload.channel() != UNKNOWN) {
            payload.channel().handle(payload, context);
        }
    }
}
