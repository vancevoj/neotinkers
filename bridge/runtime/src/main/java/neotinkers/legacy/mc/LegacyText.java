package neotinkers.legacy.mc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/** NBT file IO and JSON text calls that take explicit limits or registries in 1.21.1. */
public final class LegacyText {
    private LegacyText() {
    }

    public static CompoundTag readCompressed(File file) throws IOException {
        return NbtIo.readCompressed(file.toPath(), NbtAccounter.unlimitedHeap());
    }

    public static CompoundTag readCompressed(InputStream in) throws IOException {
        return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
    }

    public static void writeCompressed(CompoundTag tag, File file) throws IOException {
        NbtIo.writeCompressed(tag, file.toPath());
    }

    public static String toJson(Component component) {
        return Component.Serializer.toJson(component, LegacyContext.registries());
    }

    public static MutableComponent fromJson(String json) {
        return Component.Serializer.fromJson(json, LegacyContext.registries());
    }

    /**
     * {@code new Component.Serializer()}: the 1.20.1 Gson adapter for components. 1.21.1 has no such adapter (the class
     * only holds static helpers); legacy code passes it to Gson builders, which Neo Mantle covers for books. Null is
     * returned and the book registration skips it.
     */
    public static net.minecraft.network.chat.Component.Serializer componentSerializer() {
        return null;
    }
}
