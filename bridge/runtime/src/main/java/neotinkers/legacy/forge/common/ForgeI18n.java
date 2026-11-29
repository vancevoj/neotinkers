package neotinkers.legacy.forge.common;

import net.neoforged.fml.i18n.FMLTranslations;

/** Stands in for Forge's {@code net.minecraftforge.common.ForgeI18n}: FML's translations under the old names. */
public final class ForgeI18n {
    private ForgeI18n() {
    }

    /** The translation pattern for the key, or the key itself when there is none (as Forge did). */
    public static String getPattern(String key) {
        return FMLTranslations.getPattern(key, () -> key);
    }

    public static String parseMessage(String key, Object... args) {
        return FMLTranslations.parseMessage(key, args);
    }

    public static String parseFormat(String format, Object... args) {
        return FMLTranslations.parseFormat(format, args);
    }

    public static String stripControlCodes(String text) {
        return FMLTranslations.stripControlCodes(text);
    }
}
