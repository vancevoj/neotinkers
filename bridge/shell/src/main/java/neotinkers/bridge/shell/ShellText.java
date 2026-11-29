package neotinkers.bridge.shell;

import java.nio.file.Path;
import java.util.List;

/**
 * Text for ModLoadingIssue warnings. The bridge puts the whole English sentence in the translation key: FML has no
 * translation for it, so FMLTranslations.parseMessageWithFallback uses the key itself as the pattern, and the
 * server log prints the key as is. The pattern goes through MessageFormat on the client, where an ASCII apostrophe
 * starts a quoted section, braces are arguments and a percent sign followed by a letter is a format code, so those
 * characters are replaced in every dynamic part.
 */
public final class ShellText {
    private ShellText() {
    }

    /** Makes text safe as a FML message pattern (apostrophe to a typographic one, braces to parentheses). */
    public static String safe(String s) {
        if (s == null) {
            return "";
        }
        return s.replace('\'', '’').replace('{', '(').replace('}', ')').replace("%", " percent")
                .replace('\u2014', ',').replace('\u2013', ',').replace('\n', ' ').replace('\r', ' ').strip();
    }

    public static String engineFailed(List<Path> claimed, Throwable t) {
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < claimed.size(); i++) {
            names.append(i == 0 ? "" : ", ").append(claimed.get(i).getFileName());
        }
        return safe("The Neo Tinkers' addon bridge failed, so " + claimed.size() + " legacy addon"
                + (claimed.size() == 1 ? " was" : "s were") + " not loaded: " + names + ". Neo Tinkers' itself loaded normally. "
                + "The log has the details (" + t.getClass().getSimpleName() + ").");
    }

    public static String neoTinkersMissing(Throwable t) {
        return safe("Neo Tinkers' could not be loaded from its jar: " + t.getClass().getSimpleName() + ": " + t.getMessage()
                + ". Download the jar again.");
    }

    public static String configProblem(String problem) {
        return safe("config/" + ShellConfig.FILE_NAME + " " + problem + ". The Neo Tinkers' addon bridge used its default settings for it.");
    }
}
