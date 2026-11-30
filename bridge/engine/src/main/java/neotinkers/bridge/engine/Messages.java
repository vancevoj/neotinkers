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

    /**
     * Mods whose Minecraft 1.21.1 releases are behind the 1.20.1 ones with the same version numbers: the newest 1.21.1
     * release, for addons that need a newer one.
     */
    private static final java.util.Map<String, String> NEWEST_FOR_1_21_1 = java.util.Map.of("gtceu", "7.0.2");

    /**
     * "it needs GregTech CEu Modern 7.5.0 or newer, and ..." when the addon needs a version of a mod that has no release
     * for Minecraft 1.21.1 yet (checked against the installed version, or the newest 1.21.1 release when not installed);
     * null otherwise.
     */
    static String versionGap(String modId, String range, String installed) {
        String newest = NEWEST_FOR_1_21_1.get(modId);
        if (newest == null || range == null) {
            return null;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*\\[\\s*([0-9][0-9.]*)").matcher(range);
        if (!m.find()) {
            return null;
        }
        String min = m.group(1).replaceAll("\\.+$", "");
        String have = installed != null ? installed : newest;
        if (compareVersions(have, min) >= 0) {
            return null;
        }
        String name = MOD_NAMES.getOrDefault(modId, modId);
        return "it needs " + name + " " + min + " or newer, and " + (installed != null
                ? "the installed " + name + " is " + installed
                : "the newest " + name + " for Minecraft 1.21.1 is " + newest) + " (support for it is not planned for now)";
    }

    /** Addons the bridge does not run, by choice, with the reason the player sees (mod id to reason). */
    private static final java.util.Map<String, String> NOT_SUPPORTED = java.util.Map.of(
            "ticex", "it is built on AddonAPI's Minecraft 1.20.1 module system, which AddonAPI rewrote for 1.21.1 (support for it is not planned for now)",
            "mysticalagradditions", "Mystical Agradditions has its own NeoForge version for Minecraft 1.21.1: use Mystical Agradditions 8.0.15 or newer instead of this jar");

    /** The by choice skip reason for any of the addon's mod ids, or null */
    static String notSupported(java.util.Collection<String> modIds) {
        for (String id : modIds) {
            String reason = NOT_SUPPORTED.get(id);
            if (reason != null) {
                return reason;
            }
        }
        return null;
    }

    /** Numeric comparison of dotted versions; text after the numbers is ignored. */
    static int compareVersions(String a, String b) {
        String[] x = a.replaceAll("[^0-9.].*$", "").split("\\.");
        String[] y = b.replaceAll("[^0-9.].*$", "").split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int c = new java.math.BigInteger(i < x.length && !x[i].isEmpty() ? x[i] : "0")
                    .compareTo(new java.math.BigInteger(i < y.length && !y[i].isEmpty() ? y[i] : "0"));
            if (c != 0) {
                return c;
            }
        }
        return 0;
    }

    static String nowOff(String name, String modId) {
        return ShellText.safe(name + " (" + modId + ") was loaded through the addon bridge last time but is not loaded now. "
                + "Its blocks and items will disappear from any world you open.");
    }

    static String refused(String name, String file) {
        return ShellText.safe(name + " (" + file + ") was translated by the addon bridge but NeoForge did not accept the result. "
                + "It was not loaded; the log has the details.");
    }

    /** A translated addon left out at the last step, so the game does not stop on it. */
    static String leftOut(String name, String file, String reason) {
        return ShellText.safe("Not loaded: " + name + " (" + file + ") was translated by the addon bridge but was left out because "
                + reason + ". Neo Tinkers' and the other addons load without it.");
    }

    static String descriptionNote(String file) {
        return "Loaded through the Neo Tinkers' addon bridge from the Minecraft 1.20.1 jar " + file + ".";
    }
}
