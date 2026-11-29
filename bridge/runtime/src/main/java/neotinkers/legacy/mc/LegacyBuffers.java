package neotinkers.legacy.mc;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntFunction;

/** 1.20.1 FriendlyByteBuf collection helpers with Writer and Reader lambdas (1.21.1 takes stream codecs). */
public final class LegacyBuffers {
    private LegacyBuffers() {
    }

    public static <T> void writeCollection(FriendlyByteBuf buf, Collection<T> values, BufWriter<T> writer) {
        buf.writeVarInt(values.size());
        for (T value : values) {
            writer.accept(buf, value);
        }
    }

    public static <T, C extends Collection<T>> C readCollection(FriendlyByteBuf buf, IntFunction<C> factory, BufReader<T> reader) {
        int size = buf.readVarInt();
        C out = factory.apply(size);
        for (int i = 0; i < size; i++) {
            out.add(reader.apply(buf));
        }
        return out;
    }

    public static <T> List<T> readList(FriendlyByteBuf buf, BufReader<T> reader) {
        return readCollection(buf, ArrayList::new, reader);
    }

    public static <T> void writeOptional(FriendlyByteBuf buf, Optional<T> value, BufWriter<T> writer) {
        buf.writeBoolean(value.isPresent());
        value.ifPresent(v -> writer.accept(buf, v));
    }

    public static <T> Optional<T> readOptional(FriendlyByteBuf buf, BufReader<T> reader) {
        return buf.readBoolean() ? Optional.of(reader.apply(buf)) : Optional.empty();
    }

    public static <K, V> void writeMap(FriendlyByteBuf buf, Map<K, V> map, BufWriter<K> keys, BufWriter<V> values) {
        buf.writeVarInt(map.size());
        map.forEach((k, v) -> {
            keys.accept(buf, k);
            values.accept(buf, v);
        });
    }

    public static <K, V> Map<K, V> readMap(FriendlyByteBuf buf, BufReader<K> keys, BufReader<V> values) {
        int size = buf.readVarInt();
        Map<K, V> out = new HashMap<>();
        for (int i = 0; i < size; i++) {
            out.put(keys.apply(buf), values.apply(buf));
        }
        return out;
    }
}
