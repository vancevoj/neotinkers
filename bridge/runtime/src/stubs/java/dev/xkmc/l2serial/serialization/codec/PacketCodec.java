// Compile only stub of the L2 Serial 3 (1.21.1, xkmc, LGPL) serializer the bridge uses; never packaged, the real one ships in L2 Library.
package dev.xkmc.l2serial.serialization.codec;

public class PacketCodec {
    public static <T> T from(net.minecraft.network.RegistryFriendlyByteBuf buf, Class<T> cls, T ans) {
        throw new AbstractMethodError();
    }

    public static <T extends R, R> void to(net.minecraft.network.RegistryFriendlyByteBuf buf, T obj, Class<R> cls) {
        throw new AbstractMethodError();
    }
}
