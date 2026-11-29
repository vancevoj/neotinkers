package neotinkers.bridge.engine;

import neotinkers.bridge.shell.ShellText;

/** Player facing text: plain English, no dashes, made safe for FML's message format by {@link ShellText#safe}. */
final class Messages {
    static final String CONTAINS_CODE = "it contains code, and this build of the Neo Tinkers' addon bridge only runs data addons yet";

    private Messages() {
    }

    static String unverifiedLoaded(String name, String file) {
        return ShellText.safe(name + " (" + file + ") is a Minecraft 1.20.1 Tinkers addon that is not on the Neo Tinkers' verified list. "
                + "It was loaded through the addon bridge at your own risk: it may damage your worlds, so keep backups.");
    }

    static String skipped(String name, String file, String reason, String report) {
        return ShellText.safe(name + " (" + file + ") was not loaded: " + reason + ". Details: " + report + ".");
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
