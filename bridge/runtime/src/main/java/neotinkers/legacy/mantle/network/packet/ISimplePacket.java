package neotinkers.legacy.mantle.network.packet;

import neotinkers.legacy.forge.network.NetworkEvent;
import net.minecraft.network.FriendlyByteBuf;

import java.util.function.Supplier;

/** Mantle 1.20.1 {@code ISimplePacket}: Neo Mantle's packets are payloads now, legacy packets stay simple messages. */
public interface ISimplePacket {
    void encode(FriendlyByteBuf buf);

    void handle(Supplier<NetworkEvent.Context> context);
}
