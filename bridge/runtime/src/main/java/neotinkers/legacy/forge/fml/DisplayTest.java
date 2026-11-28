package neotinkers.legacy.forge.fml;

import java.util.function.BiPredicate;
import java.util.function.Supplier;

/**
 * Forge's {@code IExtensionPoint.DisplayTest}: told the server list whether a mod must be present on both sides.
 * NeoForge 21 reads that from {@code neoforge.mods.toml} instead, so registering one is accepted and ignored (see
 * {@link LegacyExtensionPoints}).
 */
public record DisplayTest(Supplier<String> suppliedVersion, BiPredicate<String, Boolean> remoteVersionTest) {
    /** Forge's marker version for "ignore the server version" (the value is never compared here). */
    public static final String IGNORESERVERONLY = "OHNOES";

    public DisplayTest(String version, BiPredicate<String, Boolean> remoteVersionTest) {
        this(() -> version, remoteVersionTest);
    }
}
