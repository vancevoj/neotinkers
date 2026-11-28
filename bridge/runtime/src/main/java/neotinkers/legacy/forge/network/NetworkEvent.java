package neotinkers.legacy.forge.network;

import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

/**
 * Holder of Forge's {@code NetworkEvent.Context}, the context a message handler gets. Here it wraps NeoForge's
 * {@link IPayloadContext} of the runtime payload that carried the message.
 */
public final class NetworkEvent {
    private NetworkEvent() {
    }

    public static final class Context {
        private final IPayloadContext context;
        private final NetworkDirection direction;
        private boolean packetHandled;

        public Context(IPayloadContext context) {
            this.context = context;
            this.direction = context.flow().isServerbound() ? NetworkDirection.PLAY_TO_SERVER : NetworkDirection.PLAY_TO_CLIENT;
        }

        public NetworkDirection getDirection() {
            return direction;
        }

        /** Runs the task on the main thread of the receiving side. */
        public CompletableFuture<Void> enqueueWork(Runnable task) {
            return context.enqueueWork(task);
        }

        /** The sending player when the message was received on the server, else null. */
        @Nullable
        public ServerPlayer getSender() {
            return direction == NetworkDirection.PLAY_TO_SERVER && context.player() instanceof ServerPlayer sender ? sender : null;
        }

        public Connection getNetworkManager() {
            return context.connection();
        }

        /** Kept for the addon; NeoForge needs no acknowledgement. */
        public void setPacketHandled(boolean packetHandled) {
            this.packetHandled = packetHandled;
        }

        public boolean getPacketHandled() {
            return packetHandled;
        }

        /** The NeoForge context, for {@code SimpleChannel.reply}. */
        public IPayloadContext payloadContext() {
            return context;
        }
    }
}
