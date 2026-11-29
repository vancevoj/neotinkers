package neotinkers.legacy.mc;

import net.minecraft.network.FriendlyByteBuf;

import java.util.function.BiConsumer;

/** 1.20.1 {@code FriendlyByteBuf.Writer}. */
@FunctionalInterface
public interface BufWriter<T> extends BiConsumer<FriendlyByteBuf, T> {
}
