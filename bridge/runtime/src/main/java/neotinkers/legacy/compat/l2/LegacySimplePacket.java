package neotinkers.legacy.compat.l2;

import net.minecraft.network.FriendlyByteBuf;
import neotinkers.legacy.forge.network.NetworkEvent;

/** L2 Serial 1 (1.20.1) {@code SimplePacketBase}: a packet a {@link LegacyPacketHandler} sends over a legacy channel. */
public abstract class LegacySimplePacket {
    public abstract void write(FriendlyByteBuf buf);

    public abstract void handle(NetworkEvent.Context context);
}
