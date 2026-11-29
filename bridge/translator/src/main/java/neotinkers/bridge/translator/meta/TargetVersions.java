package neotinkers.bridge.translator.meta;

/**
 * Versions of the running 1.21.1 environment that translated metadata points at.
 *
 * @param minecraft  Minecraft version, {@code 1.21.1}
 * @param loaderRange FML loader range for {@code loaderVersion}, NeoForge 21.1 uses FML 4
 * @param tconstruct installed Neo Tinkers' version string (as its neoforge.mods.toml reports it)
 * @param mantle     installed Neo Mantle version string
 */
public record TargetVersions(String minecraft, String loaderRange, String tconstruct, String mantle) {
    public static final String MINECRAFT = "1.21.1";
    public static final String LOADER_RANGE = "[4,)";

    public static TargetVersions of(String tconstruct, String mantle) {
        return new TargetVersions(MINECRAFT, LOADER_RANGE, tconstruct, mantle);
    }
}
