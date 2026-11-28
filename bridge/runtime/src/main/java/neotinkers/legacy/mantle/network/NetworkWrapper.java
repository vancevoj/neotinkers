package neotinkers.legacy.mantle.network;

import com.mojang.logging.LogUtils;
import neotinkers.legacy.forge.network.NetworkDirection;
import neotinkers.legacy.forge.network.NetworkEvent;
import neotinkers.legacy.forge.network.NetworkRegistry;
import neotinkers.legacy.forge.network.PacketDistributor;
import neotinkers.legacy.forge.network.simple.SimpleChannel;
import neotinkers.legacy.mantle.network.packet.ISimplePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Mantle 1.20.1 {@code NetworkWrapper} for legacy addons: a simple channel with Mantle's helpers, running over the
 * legacy runtime's simple channel emulation. Neo Mantle's own NetworkWrapper works with payloads and is a different API.
 */
public class NetworkWrapper {
    private static final Logger LOG = LogUtils.getLogger();
    public final SimpleChannel network;
    private int id = 0;

    @Deprecated
    public NetworkWrapper(ResourceLocation channelName) {
        this(channelName, "1");
    }

    public NetworkWrapper(ResourceLocation channelName, String version) {
        this.network = NetworkRegistry.ChannelBuilder.named(channelName)
                .clientAcceptedVersions(version::equals)
                .serverAcceptedVersions(version::equals)
                .networkProtocolVersion(() -> version)
                .simpleChannel();
    }

    public <MSG extends ISimplePacket> void registerPacket(Class<MSG> clazz, Function<FriendlyByteBuf, MSG> decoder, @Nullable NetworkDirection direction) {
        registerPacket(clazz, ISimplePacket::encode, decoder, ISimplePacket::handle, direction);
    }

    public <MSG> void registerPacket(Class<MSG> clazz, BiConsumer<MSG, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, MSG> decoder,
                                     BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer, @Nullable NetworkDirection direction) {
        registerPacketNoLogger(clazz, wrapLogger(clazz, encoder), wrapLogger(clazz, decoder), consumer, direction);
    }

    public <MSG> void registerPacketNoLogger(Class<MSG> clazz, BiConsumer<MSG, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, MSG> decoder,
                                             BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer, @Nullable NetworkDirection direction) {
        this.network.registerMessage(this.id++, clazz, encoder, decoder, consumer, Optional.ofNullable(direction));
    }

    private static <MSG> BiConsumer<MSG, FriendlyByteBuf> wrapLogger(Class<MSG> clazz, BiConsumer<MSG, FriendlyByteBuf> encoder) {
        return (message, buffer) -> {
            try {
                encoder.accept(message, buffer);
            } catch (RuntimeException e) {
                LOG.error("Exception while encoding packet of class {}", clazz.getName(), e);
                throw e;
            }
        };
    }

    private static <MSG> Function<FriendlyByteBuf, MSG> wrapLogger(Class<MSG> clazz, Function<FriendlyByteBuf, MSG> decoder) {
        return buffer -> {
            try {
                return decoder.apply(buffer);
            } catch (RuntimeException e) {
                LOG.error("Exception while decoding packet of class {}", clazz.getName(), e);
                throw e;
            }
        };
    }

    public void sendToServer(Object msg) {
        this.network.sendToServer(msg);
    }

    public void send(PacketDistributor.PacketTarget target, Object message) {
        network.send(target, message);
    }

    public void sendVanillaPacket(Packet<?> packet, Entity player) {
        if (player instanceof ServerPlayer sPlayer) {
            sPlayer.connection.send(packet);
        }
    }

    public void sendTo(Object msg, Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            sendTo(msg, serverPlayer);
        }
    }

    public void sendTo(Object msg, ServerPlayer player) {
        if (!(player instanceof FakePlayer)) {
            network.sendTo(msg, player.connection.getConnection(), NetworkDirection.PLAY_TO_CLIENT);
        }
    }

    public void sendToClientsAround(Object msg, ServerLevel serverWorld, BlockPos position) {
        LevelChunk chunk = serverWorld.getChunkAt(position);
        network.send(PacketDistributor.TRACKING_CHUNK.with(() -> chunk), msg);
    }

    public void sendToTrackingAndSelf(Object msg, Entity entity) {
        this.network.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), msg);
    }

    public void sendToTracking(Object msg, Entity entity) {
        this.network.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), msg);
    }
}
