package neotinkers.legacy.mc;

import net.minecraft.network.FriendlyByteBuf;

import java.util.function.Function;

/** 1.20.1 {@code FriendlyByteBuf.Reader}. */
@FunctionalInterface
public interface BufReader<T> extends Function<FriendlyByteBuf, T> {
}
