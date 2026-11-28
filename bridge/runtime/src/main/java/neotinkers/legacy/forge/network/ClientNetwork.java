package neotinkers.legacy.forge.network;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;

/** Client only: sends a vanilla packet to the server through the current connection. */
final class ClientNetwork {
    private ClientNetwork() {
    }

    static void sendToServer(Packet<?> packet) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            connection.send(packet);
        }
    }
}
