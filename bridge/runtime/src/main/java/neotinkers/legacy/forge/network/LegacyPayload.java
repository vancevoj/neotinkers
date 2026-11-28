package neotinkers.legacy.forge.network;

import neotinkers.legacy.LegacyRuntime;
import neotinkers.legacy.forge.network.simple.SimpleChannel;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * The one NeoForge payload that carries every message of every legacy {@link SimpleChannel}: channel name, the
 * addon's message index and the bytes the addon's encoder wrote. As in Forge the message is encoded when it is sent,
 * on the sending thread, and decoded on the network thread when it arrives ({@code message} is then set). In memory
 * connections (single player) hand the payload over without the codec; the handler then decodes the bytes itself, so
 * the receiving side always gets its own message object. The data is length prefixed, so a decoder that reads less
 * than was written cannot break the packet (Forge tolerated that too).
 */
public record LegacyPayload(SimpleChannel channel, int index, byte[] data, @Nullable Object message) implements CustomPacketPayload {
    public static final Type<LegacyPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(LegacyRuntime.MOD_ID, "simple_channel"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LegacyPayload> CODEC = StreamCodec.of(LegacyPayload::write, LegacyPayload::read);

    @Override
    public Type<LegacyPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buf, LegacyPayload payload) {
        buf.writeResourceLocation(payload.channel.getName());
        buf.writeVarInt(payload.index);
        buf.writeByteArray(payload.data);
    }

    private static LegacyPayload read(RegistryFriendlyByteBuf buf) {
        ResourceLocation name = buf.readResourceLocation();
        int index = buf.readVarInt();
        byte[] data = buf.readByteArray();
        SimpleChannel channel = LegacyChannels.get(name);
        if (channel == null) {
            LegacyRuntime.LOG.warn("Dropping legacy message {} on unknown channel {}", index, name);
            return new LegacyPayload(LegacyChannels.UNKNOWN, index, data, null);
        }
        return new LegacyPayload(channel, index, data, channel.decode(index, data, buf.registryAccess()));
    }
}
