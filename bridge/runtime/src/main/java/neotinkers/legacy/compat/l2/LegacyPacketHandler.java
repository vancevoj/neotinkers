package neotinkers.legacy.compat.l2;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import neotinkers.legacy.forge.network.NetworkDirection;
import neotinkers.legacy.forge.network.NetworkRegistry;
import neotinkers.legacy.forge.network.PacketDistributor;
import neotinkers.legacy.forge.network.simple.SimpleChannel;

import java.util.function.Function;

/**
 * L2 Serial 1 (1.20.1) {@code BasePacketHandler}: a channel with the packet classes the addon lists. It runs on a legacy
 * channel of the runtime, as Forge's SimpleChannel did on 1.20.1; handlers run on the main thread like L2's did.
 */
public class LegacyPacketHandler {
    public final ResourceLocation CHANNEL_NAME;
    public final int NETWORK_VERSION;
    public final String NETWORK_VERSION_STR;
    public SimpleChannel channel;
    private int nextId = 0;

    @SafeVarargs
    public LegacyPacketHandler(ResourceLocation name, int version, Function<LegacyPacketHandler, LoadedPacket<?>>... packets) {
        this.CHANNEL_NAME = name;
        this.NETWORK_VERSION = version;
        this.NETWORK_VERSION_STR = String.valueOf(version);
        this.channel = NetworkRegistry.newSimpleChannel(name, () -> NETWORK_VERSION_STR, v -> true, v -> true);
        for (Function<LegacyPacketHandler, LoadedPacket<?>> packet : packets) {
            packet.apply(this);
        }
    }

    public <T extends LegacySimplePacket> LoadedPacket<T> create(Class<T> type, Function<FriendlyByteBuf, T> decoder, NetworkDirection direction) {
        channel.messageBuilder(type, nextId++, direction)
                .encoder(LegacySimplePacket::write)
                .decoder(decoder)
                .consumerMainThread((packet, context) -> packet.handle(context.get()))
                .add();
        return new LoadedPacket<>(type);
    }

    public <T extends LegacySerialPacket> LoadedPacket<T> create(Class<T> type, NetworkDirection direction) {
        return create(type, buf -> LegacySerialPacket.serial(type, buf), direction);
    }

    /** L2 Library 2 registered the packets in common setup; here they are registered when the handler is made */
    public void registerPackets() {
    }

    public void toServer(LegacySimplePacket packet) {
        channel.sendToServer(packet);
    }

    public void toTrackingPlayers(LegacySimplePacket packet, Entity entity) {
        channel.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), packet);
    }

    public void toClientPlayer(LegacySimplePacket packet, ServerPlayer player) {
        channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public void toAllClient(LegacySimplePacket packet) {
        channel.send(PacketDistributor.ALL.noArg(), packet);
    }

    public void sendToNear(Level level, BlockPos pos, int range, Object packet) {
        channel.send(PacketDistributor.NEAR.with(PacketDistributor.TargetPoint.p(pos.getX(), pos.getY(), pos.getZ(), (double) range * range, level.dimension())), packet);
    }

    /** A registered packet class */
    public static final class LoadedPacket<T> {
        private final Class<T> type;

        LoadedPacket(Class<T> type) {
            this.type = type;
        }

        public Class<T> type() {
            return type;
        }
    }
}
