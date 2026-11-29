package neotinkers.bridge.engine;

import neotinkers.bridge.shell.ShellText;

/** Player facing text: plain English, no dashes, made safe for FML's message format by {@link ShellText#safe}. */
final class Messages {
    static final String CONTAINS_CODE = "it contains code, and this build of the Neo Tinkers' addon bridge only runs data addons yet";

    private Messages() {
    }

    /** The one general warning when Minecraft 1.20.1 addons run: every loaded addon by name. */
    static String running(java.util.List<String> names) {
        String list = names.size() == 1 ? names.get(0)
                : String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
        return ShellText.safe("Neo Tinkers' is running " + (names.size() == 1 ? "a Forge 1.20.1 Tinkers addon" : names.size() + " Forge 1.20.1 Tinkers addons")
                + " through its compatibility layer: " + list + ". This is experimental: an addon may not work fully or may damage your worlds, so keep backups.");
    }

    /** A separate warning for every addon that cannot run. */
    static String skipped(String name, String file, String reason, String report) {
        return ShellText.safe("Not loaded: " + name + " (" + file + ") cannot run with Neo Tinkers' because " + reason + ". Details: " + report + ".");
    }

    /** Readable names of mods addons often need, with the version to install. */
    private static final java.util.Map<String, String> MOD_NAMES = java.util.Map.ofEntries(
            java.util.Map.entry("jsonthings", "JSON Things"), java.util.Map.entry("farmersdelight", "Farmer's Delight"),
            java.util.Map.entry("create", "Create"), java.util.Map.entry("jei", "JEI"), java.util.Map.entry("curios", "Curios API"),
            java.util.Map.entry("patchouli", "Patchouli"), java.util.Map.entry("irons_spellbooks", "Iron's Spells 'n Spellbooks"),
            java.util.Map.entry("epicfight", "Epic Fight"), java.util.Map.entry("emi", "EMI"), java.util.Map.entry("ponder", "Ponder"),
            java.util.Map.entry("bloodmagic", "Blood Magic"), java.util.Map.entry("gtceu", "GregTech CEu Modern"),
            java.util.Map.entry("attributeslib", "Apothic Attributes"), java.util.Map.entry("kubejs", "KubeJS"));

    /** "it needs JSON Things for Minecraft 1.21.1, which is not installed" */
    static String needs(java.util.Collection<String> modIds) {
        java.util.List<String> names = modIds.stream().map(id -> MOD_NAMES.containsKey(id) ? MOD_NAMES.get(id) + " (" + id + ")" : id).toList();
        return "it needs " + String.join(", ", names) + " for Minecraft 1.21.1, which " + (names.size() == 1 ? "is" : "are") + " not installed";
    }

    static String nowOff(String name, String modId) {
        return ShellText.safe(name + " (" + modId + ") was loaded through the addon bridge last time but is not loaded now. "
                + "Its blocks and items will disappear from any world you open.");
    }

    static String refused(String name, String file) {
        return ShellText.safe(name + " (" + file + ") was translated by the addon bridge but NeoForge did not accept the result. "
                + "It was not loaded; the log has the details.");
    }

    static String descriptionNote(String file) {
        return "Loaded through the Neo Tinkers' addon bridge from the Minecraft 1.20.1 jar " + file + ".";
    }
}
