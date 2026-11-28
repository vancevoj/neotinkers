package neotinkers.legacy.mc.client;

import slimeknights.mantle.client.book.BookLoader;

import java.lang.reflect.Type;

/** Mantle book loading from 1.20.1 addons. */
public final class LegacyBooks {
    private LegacyBooks() {
    }

    /**
     * {@code BookLoader.registerGsonTypeAdapter(type, adapter)}: a null adapter is the stand-in for 1.20.1's
     * {@code new Component.Serializer()}, which Neo Mantle already registers for books itself, so it is skipped.
     */
    public static void registerGsonTypeAdapter(Type type, Object adapter) {
        if (adapter != null) {
            BookLoader.registerGsonTypeAdapter(type, adapter);
        }
    }
}
