package neotinkers.legacy.forge.network.simple;

import neotinkers.legacy.forge.network.NetworkDirection;
import neotinkers.legacy.forge.network.NetworkEvent;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Holder of Forge's {@code IndexedMessageCodec.MessageHandler}, the registration of one message type of a channel. */
public final class IndexedMessageCodec {
    private IndexedMessageCodec() {
    }

    /**
     * One registered message: its index, class, codec, handler and the direction it may travel (null: both).
     *
     * @param mainThread the handler runs on the main thread ({@code consumerMainThread}) instead of the network thread
     */
    public record MessageHandler<M>(int index, Class<M> messageType, @Nullable BiConsumer<M, FriendlyByteBuf> encoder,
                                    @Nullable Function<FriendlyByteBuf, M> decoder,
                                    @Nullable BiConsumer<M, Supplier<NetworkEvent.Context>> consumer,
                                    @Nullable NetworkDirection direction, boolean mainThread) {
    }
}
