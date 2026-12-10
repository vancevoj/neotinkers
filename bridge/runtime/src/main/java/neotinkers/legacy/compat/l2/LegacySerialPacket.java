package neotinkers.legacy.compat.l2;

import dev.xkmc.l2serial.serialization.codec.PacketCodec;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * L2 Serial 1 (1.20.1) {@code SerialPacketBase}: a packet class whose {@code @SerialField} fields are its content. L2 Serial 3
 * only sends records, so these go over a legacy channel and L2 Serial 3's codec writes and reads the fields (the field
 * annotations are renamed to L2 Serial 3's markers by the bridge).
 */
public abstract class LegacySerialPacket extends LegacySimplePacket {
    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public final void write(FriendlyByteBuf buf) {
        PacketCodec.to((RegistryFriendlyByteBuf) buf, this, (Class) getClass());
    }

    /** Reads a packet of the given class (it needs a no argument constructor, as on 1.20.1) */
    public static <T extends LegacySerialPacket> T serial(Class<T> type, FriendlyByteBuf buf) {
        try {
            T packet = type.getDeclaredConstructor().newInstance();
            return PacketCodec.from((RegistryFriendlyByteBuf) buf, type, packet);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("L2 packet " + type.getName() + " has no usable no argument constructor", e);
        }
    }
}
