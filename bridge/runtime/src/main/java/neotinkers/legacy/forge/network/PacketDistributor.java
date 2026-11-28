package neotinkers.legacy.forge.network;

import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Forge's {@code PacketDistributor}: who receives a message. Each distributor turns its argument into the list of
 * receiving players (or the server); legacy payloads only go to players whose connection has the runtime channel,
 * since NeoForge refuses to send a payload to a client that did not negotiate it.
 */
public final class PacketDistributor<T> {
    public static final PacketDistributor<ServerPlayer> PLAYER = clientbound(player -> List.of(player));
    public static final PacketDistributor<ResourceKey<Level>> DIMENSION = clientbound(dim -> {
        ServerLevel level = server().getLevel(dim);
        return level == null ? List.of() : level.players();
    });
    public static final PacketDistributor<TargetPoint> NEAR = clientbound(PacketDistributor::near);
    public static final PacketDistributor<Void> ALL = clientbound(none -> server().getPlayerList().getPlayers());
    public static final PacketDistributor<Void> SERVER = new PacketDistributor<>(null, NetworkDirection.PLAY_TO_SERVER);
    public static final PacketDistributor<Entity> TRACKING_ENTITY = clientbound(entity -> watching(entity, false));
    public static final PacketDistributor<Entity> TRACKING_ENTITY_AND_SELF = clientbound(entity -> watching(entity, true));
    public static final PacketDistributor<LevelChunk> TRACKING_CHUNK = clientbound(
            chunk -> ((ServerLevel) chunk.getLevel()).getChunkSource().chunkMap.getPlayers(chunk.getPos(), false));
    public static final PacketDistributor<List<Connection>> NMLIST = new PacketDistributor<>(null, NetworkDirection.PLAY_TO_CLIENT);

    /** Receiving players for the distributor argument; null for the server and connection list distributors. */
    @Nullable
    private final Function<Object, List<ServerPlayer>> players;
    private final NetworkDirection direction;

    private PacketDistributor(@Nullable Function<Object, List<ServerPlayer>> players, NetworkDirection direction) {
        this.players = players;
        this.direction = direction;
    }

    @SuppressWarnings("unchecked")
    private static <T> PacketDistributor<T> clientbound(Function<T, List<ServerPlayer>> players) {
        return new PacketDistributor<>((Function<Object, List<ServerPlayer>>) players, NetworkDirection.PLAY_TO_CLIENT);
    }

    public PacketTarget with(Supplier<T> input) {
        return new PacketTarget(this, input.get());
    }

    public PacketTarget noArg() {
        return new PacketTarget(this, null);
    }

    public NetworkDirection getDirection() {
        return direction;
    }

    private static MinecraftServer server() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            throw new IllegalStateException("no server is running");
        }
        return server;
    }

    private static List<ServerPlayer> near(TargetPoint point) {
        ServerLevel level = server().getLevel(point.dim);
        if (level == null) {
            return List.of();
        }
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (player != point.excluded && player.distanceToSqr(point.x, point.y, point.z) < point.r2 * point.r2) {
                out.add(player);
            }
        }
        return out;
    }

    private static List<ServerPlayer> watching(Entity entity, boolean self) {
        List<ServerPlayer> out = new ArrayList<>(((ServerLevel) entity.level()).getChunkSource().chunkMap.getPlayersWatching(entity));
        if (self && entity instanceof ServerPlayer player && !out.contains(player)) {
            out.add(player);
        }
        return out;
    }

    /** A distributor with its argument: where {@code SimpleChannel.send} delivers. */
    public static final class PacketTarget {
        private final PacketDistributor<?> distributor;
        @Nullable
        private final Object argument;

        private PacketTarget(PacketDistributor<?> distributor, @Nullable Object argument) {
            this.distributor = distributor;
            this.argument = argument;
        }

        public NetworkDirection getDirection() {
            return distributor.direction;
        }

        /** Sends a vanilla packet (Forge allowed this for any packet). Payload packets are filtered like payloads. */
        public void send(Packet<?> packet) {
            CustomPacketPayload payload = packet instanceof ClientboundCustomPayloadPacket custom ? custom.payload() : null;
            if (distributor.direction == NetworkDirection.PLAY_TO_SERVER) {
                ClientNetwork.sendToServer(packet);
                return;
            }
            if (distributor == NMLIST) {
                for (Object c : (List<?>) argument) {
                    Connection connection = (Connection) c;
                    if (payload == null || NetworkRegistry.hasChannel(connection, ConnectionProtocol.PLAY, payload.type().id())) {
                        connection.send(packet);
                    }
                }
                return;
            }
            for (ServerPlayer player : distributor.players.apply(argument)) {
                if (payload == null || player.connection.hasChannel(payload)) {
                    player.connection.send(packet);
                }
            }
        }

        /** Sends a payload of the runtime to the receivers that can read it. */
        public void send(CustomPacketPayload payload) {
            if (distributor.direction == NetworkDirection.PLAY_TO_SERVER) {
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(payload);
            } else {
                send(new ClientboundCustomPayloadPacket(payload));
            }
        }
    }

    /** Forge's {@code PacketDistributor.TargetPoint}: players within {@code r2} blocks of a point. */
    public static final class TargetPoint {
        @Nullable
        public final ServerPlayer excluded;
        public final double x;
        public final double y;
        public final double z;
        public final double r2;
        public final ResourceKey<Level> dim;

        public TargetPoint(@Nullable ServerPlayer excluded, double x, double y, double z, double r2, ResourceKey<Level> dim) {
            this.excluded = excluded;
            this.x = x;
            this.y = y;
            this.z = z;
            this.r2 = r2;
            this.dim = dim;
        }

        public TargetPoint(double x, double y, double z, double r2, ResourceKey<Level> dim) {
            this(null, x, y, z, r2, dim);
        }

        public static Supplier<TargetPoint> p(double x, double y, double z, double r2, ResourceKey<Level> dim) {
            TargetPoint point = new TargetPoint(x, y, z, r2, dim);
            return () -> point;
        }
    }
}
