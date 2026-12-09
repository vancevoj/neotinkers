package neotinkers.legacy.compat;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Iron's Spells 'n Spellbooks members that moved between its 1.20.1 and 1.21.1 versions. Needs nothing from Iron's Spells:
 * its 1.21.1 packets are NeoForge payloads.
 */
public final class IronsSpells {
    private IronsSpells() {
    }

    /**
     * {@code io.redspace.ironsspellbooks.setup.PacketDistributor.sendToPlayer(player, packet)}: Iron's Spells' own sender on
     * 1.20.1, NeoForge's {@link PacketDistributor} on 1.21.1, where every Iron's Spells packet is a payload.
     */
    public static void sendToPlayer(ServerPlayer player, Object packet) {
        if (packet instanceof CustomPacketPayload payload) {
            PacketDistributor.sendToPlayer(player, payload);
        } else {
            throw new IllegalArgumentException("Not an Iron's Spells 1.21.1 packet: " + packet);
        }
    }
}
