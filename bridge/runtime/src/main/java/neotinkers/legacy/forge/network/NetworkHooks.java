package neotinkers.legacy.forge.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;

import java.util.function.Consumer;

/**
 * Forge's {@code NetworkHooks}. Opening a menu with extra data is built into NeoForge's {@code ServerPlayer.openMenu};
 * the entity spawn packet is the vanilla one (NeoForge adds custom spawn data itself for entities that have it).
 */
public final class NetworkHooks {
    private NetworkHooks() {
    }

    public static void openScreen(ServerPlayer player, MenuProvider provider) {
        player.openMenu(provider);
    }

    public static void openScreen(ServerPlayer player, MenuProvider provider, BlockPos pos) {
        player.openMenu(provider, buf -> buf.writeBlockPos(pos));
    }

    public static void openScreen(ServerPlayer player, MenuProvider provider, Consumer<FriendlyByteBuf> extraDataWriter) {
        player.openMenu(provider, extraDataWriter::accept);
    }

    /** The vanilla add entity packet; projectiles carry their owner id as the data value, as in vanilla. */
    public static Packet<ClientGamePacketListener> getEntitySpawningPacket(Entity entity) {
        int data = entity instanceof Projectile projectile && projectile.getOwner() != null ? projectile.getOwner().getId() : 0;
        return new ClientboundAddEntityPacket(entity.getId(), entity.getUUID(), entity.getX(), entity.getY(), entity.getZ(),
                entity.getXRot(), entity.getYRot(), entity.getType(), data, entity.getDeltaMovement(), entity.getYHeadRot());
    }
}
