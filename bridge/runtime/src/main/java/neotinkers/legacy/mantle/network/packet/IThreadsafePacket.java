package neotinkers.legacy.mantle.network.packet;

import neotinkers.legacy.forge.network.NetworkEvent;

import java.util.function.Supplier;

/** Mantle 1.20.1 {@code IThreadsafePacket}: handled on the main thread. */
public interface IThreadsafePacket extends ISimplePacket {
    @Override
    default void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> handleThreadsafe(context));
        context.setPacketHandled(true);
    }

    void handleThreadsafe(NetworkEvent.Context context);
}
