package neotinkers.bridge.translator.meta;

import java.util.Map;

/** Mods whose id changed between their Minecraft 1.20.1 and 1.21.1 releases: what an addon's dependency names now. */
public final class ModIdRenames {
    private static final Map<String, String> RENAMES = Map.of(
            "attributeslib", "apothic_attributes");

    private ModIdRenames() {
    }

    /** The 1.21.1 id of a mod a 1.20.1 addon depends on */
    public static String map(String id) {
        return id == null ? null : RENAMES.getOrDefault(id, id);
    }
}
