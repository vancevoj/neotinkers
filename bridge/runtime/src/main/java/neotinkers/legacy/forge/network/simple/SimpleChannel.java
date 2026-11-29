package neotinkers.legacy.forge.network.simple;

import io.netty.buffer.Unpooled;
import neotinkers.legacy.LegacyRuntime;
import neotinkers.legacy.forge.network.LegacyPayload;
import neotinkers.legacy.forge.network.NetworkDirection;
import neotinkers.legacy.forge.network.NetworkEvent;
import neotinkers.legacy.forge.network.PacketDistributor;
import neotinkers.legacy.forge.network.simple.IndexedMessageCodec.MessageHandler;
import neotinkers.legacy.forge.registries.LegacyRegistryAccess;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Forge's {@code SimpleChannel}: indexed message types with an encoder, decoder and handler each. Messages are sent
 * inside the runtime's {@link LegacyPayload}; see there for the wire format.
 */
public class SimpleChannel {
    private final ResourceLocation name;
    private final Map<Integer, MessageHandler<?>> byIndex = new ConcurrentHashMap<>();
    private final Map<Class<?>, MessageHandler<?>> byType = new ConcurrentHashMap<>();

    public SimpleChannel(ResourceLocation name) {
        this.name = name;
    }

    public ResourceLocation getName() {
        return name;
    }

    /* Registration */

    public <M> MessageHandler<M> registerMessage(int index, Class<M> messageType, BiConsumer<M, FriendlyByteBuf> encoder,
                                                 Function<FriendlyByteBuf, M> decoder,
                                                 BiConsumer<M, Supplier<NetworkEvent.Context>> messageConsumer) {
        return add(new MessageHandler<>(index, messageType, encoder, decoder, messageConsumer, null, false));
    }

    public <M> MessageHandler<M> registerMessage(int index, Class<M> messageType, BiConsumer<M, FriendlyByteBuf> encoder,
                                                 Function<FriendlyByteBuf, M> decoder,
                                                 BiConsumer<M, Supplier<NetworkEvent.Context>> messageConsumer,
                                                 Optional<NetworkDirection> networkDirection) {
        return add(new MessageHandler<>(index, messageType, encoder, decoder, messageConsumer, networkDirection.orElse(null), false));
    }

    public <M> MessageBuilder<M> messageBuilder(Class<M> type, int id) {
        return new MessageBuilder<>(this, type, id, null);
    }

    public <M> MessageBuilder<M> messageBuilder(Class<M> type, int id, NetworkDirection direction) {
        return new MessageBuilder<>(this, type, id, direction);
    }

    <M> MessageHandler<M> add(MessageHandler<M> handler) {
        if (byIndex.putIfAbsent(handler.index(), handler) != null) {
            throw new IllegalArgumentException("Message index " + handler.index() + " is already used on channel " + name);
        }
        byType.put(handler.messageType(), handler);
        return handler;
    }

    /* Sending */

    public <M> void sendToServer(M message) {
        // a native NeoForge payload (a Neo Tinkers' packet an addon registered on its own channel) goes out natively
        if (message instanceof CustomPacketPayload nativePayload) {
            PacketDistributor.SERVER.noArg().send(nativePayload);
            return;
        }
        PacketDistributor.SERVER.noArg().send(payload(message));
    }

    public <M> void send(PacketDistributor.PacketTarget target, M message) {
        if (message instanceof CustomPacketPayload nativePayload) {
            target.send(nativePayload);
            return;
        }
        target.send(payload(message));
    }

    public <M> void sendTo(M message, Connection connection, NetworkDirection direction) {
        if (isRemotePresent(connection)) {
            connection.send(toVanillaPacket(message, direction));
        }
    }

    public <M> Packet<?> toVanillaPacket(M message, NetworkDirection direction) {
        LegacyPayload payload = payload(message);
        return direction == NetworkDirection.PLAY_TO_SERVER ? new ServerboundCustomPayloadPacket(payload) : new ClientboundCustomPayloadPacket(payload);
    }

    public <M> void reply(M message, NetworkEvent.Context context) {
        context.payloadContext().reply(payload(message));
    }

    public boolean isRemotePresent(Connection connection) {
        return NetworkRegistry.hasChannel(connection, ConnectionProtocol.PLAY, LegacyPayload.TYPE.id());
    }

    private LegacyPayload payload(Object message) {
        MessageHandler<?> handler = byType.get(message.getClass());
        if (handler == null) {
            throw new IllegalArgumentException("Message " + message.getClass().getName() + " is not registered on channel " + name);
        }
        return new LegacyPayload(this, handler.index(), encode(handler.index(), message, LegacyRegistryAccess.current()), null);
    }

    /* Payload codec and handling, called by the runtime */

    /** The message bytes as the addon's encoder writes them, with the given registry access. */
    @SuppressWarnings("unchecked")
    private byte[] encode(int index, Object message, RegistryAccess registries) {
        MessageHandler<Object> handler = (MessageHandler<Object>) byIndex.get(index);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
        try {
            if (handler.encoder() != null) {
                handler.encoder().accept(message, buf);
            }
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            return data;
        } finally {
            buf.release();
        }
    }

    /** The message the addon's decoder reads from the bytes, or null when this side has no decoder for the index. */
    @Nullable
    public Object decode(int index, byte[] data, RegistryAccess registries) {
        MessageHandler<?> handler = byIndex.get(index);
        if (handler == null || handler.decoder() == null) {
            LegacyRuntime.LOG.warn("Dropping legacy message {} on channel {}: no decoder", index, name);
            return null;
        }
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), registries, ConnectionType.NEOFORGE);
        try {
            return handler.decoder().apply(buf);
        } finally {
            buf.release();
        }
    }

    /**
     * Runs the addon handler of a received message, on the network thread or, for main thread handlers, the main
     * thread. Payloads that came through an in memory connection are decoded here.
     */
    @SuppressWarnings("unchecked")
    public void handle(LegacyPayload payload, IPayloadContext payloadContext) {
        MessageHandler<Object> handler = (MessageHandler<Object>) byIndex.get(payload.index());
        if (handler == null || handler.consumer() == null) {
            return;
        }
        NetworkEvent.Context context = new NetworkEvent.Context(payloadContext);
        if (handler.direction() != null && handler.direction() != context.getDirection()) {
            LegacyRuntime.LOG.warn("Dropping legacy message {} on channel {}: received {} but registered for {}", payload.index(), name,
                    context.getDirection(), handler.direction());
            return;
        }
        Object message = payload.message() != null ? payload.message()
                : decode(payload.index(), payload.data(), payloadContext.player().registryAccess());
        if (message == null) {
            return;
        }
        Supplier<NetworkEvent.Context> supplier = () -> context;
        if (handler.mainThread()) {
            context.enqueueWork(() -> handler.consumer().accept(message, supplier));
            context.setPacketHandled(true);
        } else {
            handler.consumer().accept(message, supplier);
        }
    }

    /** Forge's fluent message registration. */
    public static final class MessageBuilder<M> {
        private final SimpleChannel channel;
        private final Class<M> type;
        private final int id;
        private final NetworkDirection direction;
        private BiConsumer<M, FriendlyByteBuf> encoder;
        private Function<FriendlyByteBuf, M> decoder;
        private BiConsumer<M, Supplier<NetworkEvent.Context>> consumer;
        private boolean mainThread;

        MessageBuilder(SimpleChannel channel, Class<M> type, int id, NetworkDirection direction) {
            this.channel = channel;
            this.type = type;
            this.id = id;
            this.direction = direction;
        }

        public MessageBuilder<M> encoder(BiConsumer<M, FriendlyByteBuf> encoder) {
            this.encoder = encoder;
            return this;
        }

        public MessageBuilder<M> decoder(Function<FriendlyByteBuf, M> decoder) {
            this.decoder = decoder;
            return this;
        }

        public MessageBuilder<M> consumer(BiConsumer<M, Supplier<NetworkEvent.Context>> consumer) {
            return consumerNetworkThread(consumer);
        }

        public MessageBuilder<M> consumerNetworkThread(BiConsumer<M, Supplier<NetworkEvent.Context>> consumer) {
            this.consumer = consumer;
            this.mainThread = false;
            return this;
        }

        /** Forge has both overloads; addon bytecode names the one it means by descriptor. */
        @SuppressWarnings("overloads")
        public MessageBuilder<M> consumerNetworkThread(ToBooleanBiFunction<M, Supplier<NetworkEvent.Context>> handler) {
            this.consumer = (msg, ctx) -> ctx.get().setPacketHandled(handler.applyAsBool(msg, ctx));
            this.mainThread = false;
            return this;
        }

        public MessageBuilder<M> consumerMainThread(BiConsumer<M, Supplier<NetworkEvent.Context>> consumer) {
            this.consumer = consumer;
            this.mainThread = true;
            return this;
        }

        public void add() {
            channel.add(new MessageHandler<>(id, type, encoder, decoder, consumer, direction, mainThread));
        }

        /** Forge's handler shape that reports "handled" as its result. */
        @FunctionalInterface
        public interface ToBooleanBiFunction<A, B> {
            boolean applyAsBool(A a, B b);
        }
    }
}
