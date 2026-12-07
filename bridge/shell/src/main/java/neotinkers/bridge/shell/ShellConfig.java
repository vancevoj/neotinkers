package neotinkers.bridge.shell;

import neotinkers.bridge.translator.toml.Toml;
import neotinkers.bridge.translator.toml.TomlWriter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * config/neotinkers-bridge.toml. Created with comments on first run. A file that cannot be read never stops
 * the game: defaults are used and {@link #problem()} says why, so the engine can warn about it.
 *
 * @param enabled  false: claim nothing, NeoForge treats legacy jars as usual
 * @param disabled   jar file names or mod ids to switch off
 * @param codeAddons   "strict", "lenient" or "off" for addons that contain code (experimental)
 * @param crashGuard   true: an addon that crashed the game is switched off on the next start
 * @param backupWorlds true: a world is backed up before it opens without bridged addons it had
 * @param officialMantle true: Slime Knights' Mantle, when installed, loads next to Neo Mantle for the mods that need it
 * @param problem      null when the file was read cleanly
 */
public record ShellConfig(boolean enabled, List<String> disabled, String codeAddons, boolean crashGuard, boolean backupWorlds,
                          boolean officialMantle, String problem) {
    public static final String FILE_NAME = "neotinkers-bridge.toml";
    /** Code addons load only when every reference translates (the default). */
    public static final String CODE_STRICT = "strict";
    /** Code addons also load with references that could not be translated, at the player's own risk. */
    public static final String CODE_LENIENT = "lenient";
    /** Code addons are switched off, as in builds without code support. */
    public static final String CODE_OFF = "off";
    /** Launch flag that turns the bridge off for one launch: -Dneotinkers.bridge=false */
    public static final String LAUNCH_FLAG = "neotinkers.bridge";

    public ShellConfig {
        disabled = List.copyOf(disabled);
    }

    public static ShellConfig defaults() {
        return new ShellConfig(true, List.of(), CODE_STRICT, true, true, true, null);
    }

    /** True when an addon is switched off by file name or by one of its mod ids (case insensitive). */
    public boolean isDisabled(String fileName, Collection<String> modIds) {
        for (String d : disabled) {
            String x = d.trim().toLowerCase(Locale.ROOT);
            if (x.equals(fileName.toLowerCase(Locale.ROOT))) {
                return true;
            }
            for (String id : modIds) {
                if (x.equals(id.toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The launch flag wins over the file: -Dneotinkers.bridge=false switches everything off. */
    public static boolean launchFlagOff(String flagValue) {
        return flagValue != null && flagValue.trim().equalsIgnoreCase("false");
    }

    /** Reads the file, writing the commented default first when it does not exist. */
    public static ShellConfig load(Path configDir) {
        Path file = configDir.resolve(FILE_NAME);
        if (!Files.exists(file)) {
            try {
                Files.createDirectories(configDir);
                Files.writeString(file, defaultText(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                return withProblem(defaults(), "could not be created (" + e.getMessage() + ")");
            }
            return defaults();
        }
        try {
            return parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return withProblem(defaults(), "could not be read (" + e.getMessage() + ")");
        }
    }

    /** Parses config text; unknown values fall back to defaults with a problem note. */
    public static ShellConfig parse(String text) {
        Map<String, Object> t;
        try {
            t = Toml.parse(text);
        } catch (Toml.TomlException e) {
            return withProblem(defaults(), "is not valid TOML (" + e.getMessage() + ")");
        }
        List<String> problems = new ArrayList<>();
        boolean enabled = true;
        Object e = t.get("enabled");
        if (e instanceof Boolean b) {
            enabled = b;
        } else if (e != null) {
            problems.add("enabled must be true or false");
        }
        // "mode" (all or verified_only) came from builds with a verified list; it is ignored now
        List<String> disabled = new ArrayList<>();
        Object d = t.get("disabled");
        if (d instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof String s && !s.isBlank()) {
                    disabled.add(s.trim());
                }
            }
        } else if (d != null) {
            problems.add("disabled must be a list of file names or mod ids");
        }
        String code = CODE_STRICT;
        Object c = t.get("code_addons");
        if (c instanceof String s && (s.equals(CODE_STRICT) || s.equals(CODE_LENIENT) || s.equals(CODE_OFF))) {
            code = s;
        } else if (c != null) {
            problems.add("code_addons must be \"strict\", \"lenient\" or \"off\"");
        }
        boolean crashGuard = flag(t, "crash_guard", problems);
        boolean backupWorlds = flag(t, "backup_worlds", problems);
        boolean officialMantle = flag(t, "official_mantle", problems);
        return new ShellConfig(enabled, disabled, code, crashGuard, backupWorlds, officialMantle,
                problems.isEmpty() ? null : "has invalid values: " + String.join(", ", problems));
    }

    /** A true/false setting that defaults to true (files written by older builds do not have it). */
    private static boolean flag(Map<String, Object> t, String key, List<String> problems) {
        Object v = t.get(key);
        if (v instanceof Boolean b) {
            return b;
        }
        if (v != null) {
            problems.add(key + " must be true or false");
        }
        return true;
    }

    private static ShellConfig withProblem(ShellConfig c, String problem) {
        return new ShellConfig(c.enabled(), c.disabled(), c.codeAddons(), c.crashGuard(), c.backupWorlds(), c.officialMantle(), problem);
    }

    /** The commented file written on first run. */
    public static String defaultText() {
        return new TomlWriter()
                .comment("Neo Tinkers' addon bridge")
                .comment("Loads Minecraft 1.20.1 Tinkers Construct and Mantle addons next to Neo Tinkers'.")
                .comment("Experimental build: addons with code are translated too; see code_addons below.")
                .comment("The launch flag -Dneotinkers.bridge=false turns the bridge off for one launch without editing this file.")
                .blank()
                .comment("false: the bridge does nothing and legacy addon jars get the normal NeoForge warning.")
                .kv("enabled", true)
                .blank()
                .comment("Addons to switch off, by jar file name or mod id, for example [\"Tinker-Wood-1.20.1-1.0.0.jar\", \"tinkers_wood\"].")
                .kv("disabled", List.of())
                .blank()
                .comment("Addons that contain code (experimental):")
                .comment("\"strict\": load one only when every reference in it could be translated to NeoForge 1.21.1.")
                .comment("\"lenient\": also load ones with references that could not be translated; parts of them may crash. At your own risk.")
                .comment("\"off\": switch every addon with code off.")
                .kv("code_addons", CODE_STRICT)
                .blank()
                .comment("true: an addon that crashed the game is switched off on the next start, so Neo Tinkers' and your other addons")
                .comment("keep working. It is tried again when the addon, Neo Tinkers' or NeoForge is updated. false: it stays on.")
                .kv("crash_guard", true)
                .blank()
                .comment("true: a world that has blocks or items of a bridged addon that is not loaded now is backed up first,")
                .comment("to backups/neotinkers-bridge/, because opening it without the addon removes them.")
                .kv("backup_worlds", true)
                .blank()
                .comment("true: when Slime Knights' Mantle is installed for a mod that needs it (such as Ceramics), it loads next to")
                .comment("Neo Mantle under the mod ID mantle_official, together with the mods that use it. Neo Tinkers' keeps using Neo Mantle.")
                .comment("This works even when enabled above is false. false: NeoForge keeps only one of the two Mantles, as before.")
                .kv("official_mantle", true)
                .toString();
    }
}
