package neotinkers.bridge.shell;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Finds legacy (Forge 1.20.1) Tinkers addons in the mods folder. Mirrors ModsFolderLocator's listing (files whose
 * lower case name ends in .jar, sorted by lower case name, regular files only, paths FML already located are
 * skipped) and claims a jar only when it has META-INF/mods.toml and a dependency on tconstruct or mantle (or, with
 * no such dependency declared, class files that reference Tinkers or Mantle packages) while not
 * being Tinkers or Mantle itself, and either has no META-INF/neoforge.mods.toml or is a "universal" 1.20 data jar:
 * no class files, data only in the plural 1.20 folders and none in the 1.21 ones (recipe/, tags/item/ ...).
 * A jar with both tomls that has code or 1.21 data is left to NeoForge, so the bridge never takes over a jar
 * NeoForge could load itself. Reads zip directories only, never runs code.
 */
public final class ClaimScanner {
    private static final Pattern TABLE = Pattern.compile("^\\s*\\[\\[?\\s*([A-Za-z0-9_.\"'-]+)\\s*]]?");
    private static final Pattern MOD_ID = Pattern.compile("(?:^|[\\s{,])modId\\s*=\\s*[\"']([^\"']+)[\"']");
    private static final Set<String> TARGETS = Set.of("tconstruct", "mantle");
    private static final Pattern LEGACY_DATA = Pattern.compile("^data/[^/]+/(recipes|loot_tables|advancements|tags/items|tags/blocks|tags/fluids|tags/entity_types)/.+");
    /** Package prefix of Tinkers and Mantle as it appears in class file constant pools. */
    private static final byte[] TINKERS_PACKAGES = "slimeknights/".getBytes(StandardCharsets.US_ASCII);
    private static final Pattern MODERN_DATA = Pattern.compile("^data/[^/]+/(recipe|loot_table|advancement|tags/item|tags/block|tags/fluid|tags/entity_type)/.+");

    private ClaimScanner() {
    }

    /** Claimed jars in ModsFolderLocator order. Unreadable jars are left alone (NeoForge reports them). */
    public static List<Path> scan(Path modsDir, Predicate<Path> alreadyLocated) throws IOException {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(modsDir)) {
            return out;
        }
        List<Path> files;
        try (Stream<Path> s = Files.list(modsDir)) {
            files = s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList();
        }
        for (Path p : files) {
            if (Files.isRegularFile(p) && !alreadyLocated.test(p) && claims(p)) {
                out.add(p);
            }
        }
        return out;
    }

    /** True when the jar is a legacy Tinkers or Mantle addon. */
    public static boolean claims(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry toml = zip.getEntry("META-INF/mods.toml");
            if (toml == null) {
                return false;
            }
            String text;
            try (InputStream in = zip.getInputStream(toml)) {
                text = new String(in.readNBytes(1 << 20), StandardCharsets.UTF_8);
            }
            boolean hasNeoToml = zip.getEntry("META-INF/neoforge.mods.toml") != null;
            if (isLegacyTinkersAddon(text)) {
                return !hasNeoToml || isLegacyDataOnly(zip);
            }
            // some addons use Tinkers without declaring it: claim plain Forge jars whose code references it, or that
            // are named for Tinkers and use its content in their data (Tinkers' Delight, Tinkers' Bounce Pad)
            return !hasNeoToml && !declaresTarget(text)
                    && (referencesTinkers(zip) || (namedForTinkers(text) && dataReferencesTinkers(zip)));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** True when a class file of the jar mentions a Tinkers or Mantle class (constant pool bytes, no class loading). */
    static boolean referencesTinkers(ZipFile zip) throws IOException {
        for (java.util.Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            ZipEntry e = en.nextElement();
            if (!e.getName().endsWith(".class") || e.getName().startsWith("slimeknights/")) {
                continue;
            }
            try (InputStream in = zip.getInputStream(e)) {
                if (contains(in.readNBytes(1 << 20), TINKERS_PACKAGES)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static final Pattern DISPLAY_NAME = Pattern.compile("(?:^|[\\s{,])displayName\\s*=\\s*[\"']([^\"']+)[\"']");
    private static final byte[] TINKERS_ID = "tconstruct:".getBytes(StandardCharsets.US_ASCII);

    /** True when a mod of the toml has Tinkers in its ID or display name. */
    static boolean namedForTinkers(String modsToml) {
        String section = "";
        for (String raw : modsToml.split("\r?\n")) {
            String line = stripComment(raw);
            Matcher t = TABLE.matcher(line);
            if (t.find()) {
                section = t.group(1).replace("\"", "").replace("'", "").toLowerCase(Locale.ROOT);
                line = line.substring(t.end());
            }
            if (section.equals("mods")) {
                for (Matcher m : List.of(MOD_ID.matcher(line), DISPLAY_NAME.matcher(line))) {
                    while (m.find()) {
                        String v = m.group(1).toLowerCase(Locale.ROOT);
                        if (v.contains("tinker") || v.contains("tconstruct")) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /** True when a JSON file of the jar's data or assets mentions a Tinkers ID. */
    static boolean dataReferencesTinkers(ZipFile zip) throws IOException {
        for (java.util.Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            ZipEntry e = en.nextElement();
            String n = e.getName();
            if (!n.endsWith(".json") || !(n.startsWith("data/") || n.startsWith("assets/"))) {
                continue;
            }
            try (InputStream in = zip.getInputStream(e)) {
                if (contains(in.readNBytes(1 << 20), TINKERS_ID)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean contains(byte[] data, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= data.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (data[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    /** True when the toml's [[mods]] declare tconstruct or mantle (the real thing, never claimed). */
    static boolean declaresTarget(String modsToml) {
        String section = "";
        for (String raw : modsToml.split("\r?\n")) {
            String line = stripComment(raw);
            Matcher t = TABLE.matcher(line);
            if (t.find()) {
                section = t.group(1).replace("\"", "").replace("'", "").toLowerCase(Locale.ROOT);
                line = line.substring(t.end());
            }
            if (section.equals("mods")) {
                Matcher m = MOD_ID.matcher(line);
                while (m.find()) {
                    if (TARGETS.contains(m.group(1).trim().toLowerCase(Locale.ROOT))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** True when the jar has no class files and its data uses only the plural 1.20 folders. */
    static boolean isLegacyDataOnly(ZipFile zip) {
        boolean legacy = false;
        for (java.util.Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            String name = en.nextElement().getName();
            if (name.endsWith(".class") || MODERN_DATA.matcher(name).matches()) {
                return false;
            }
            legacy |= LEGACY_DATA.matcher(name).matches();
        }
        return legacy;
    }

    /**
     * Decides from mods.toml text alone: some [[dependencies.*]] entry names tconstruct or mantle, and no [[mods]]
     * entry declares one of them. Line based on purpose, so a mods.toml strict TOML would reject still works.
     */
    public static boolean isLegacyTinkersAddon(String modsToml) {
        Set<String> own = new HashSet<>();
        Set<String> deps = new HashSet<>();
        String section = "";
        String multi = null;
        for (String raw : modsToml.split("\r?\n")) {
            // skip the inside of multi-line strings (descriptions), where a "[" or "modId" is only text
            if (multi != null) {
                if (raw.contains(multi)) {
                    raw = raw.substring(raw.indexOf(multi) + 3);
                    multi = null;
                } else {
                    continue;
                }
            }
            for (String delim : new String[]{"'''", "\"\"\""}) {
                int a = raw.indexOf(delim);
                if (a >= 0 && raw.indexOf(delim, a + 3) < 0) {
                    multi = delim;
                    raw = raw.substring(0, a);
                }
            }
            String line = stripComment(raw);
            Matcher t = TABLE.matcher(line);
            if (t.find()) {
                section = t.group(1).replace("\"", "").replace("'", "").toLowerCase(Locale.ROOT);
                line = line.substring(t.end());
            }
            Matcher m = MOD_ID.matcher(line);
            while (m.find()) {
                String id = m.group(1).trim().toLowerCase(Locale.ROOT);
                if (section.equals("mods")) {
                    own.add(id);
                } else if (section.startsWith("dependencies")) {
                    deps.add(id);
                }
            }
        }
        for (String id : TARGETS) {
            if (own.contains(id)) {
                return false;
            }
        }
        for (String id : TARGETS) {
            if (deps.contains(id)) {
                return true;
            }
        }
        return false;
    }

    private static String stripComment(String line) {
        boolean dq = false;
        boolean sq = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"' && !sq) {
                dq = !dq;
            } else if (c == '\'' && !dq) {
                sq = !sq;
            } else if (c == '#' && !dq && !sq) {
                return line.substring(0, i);
            }
        }
        return line;
    }
}
