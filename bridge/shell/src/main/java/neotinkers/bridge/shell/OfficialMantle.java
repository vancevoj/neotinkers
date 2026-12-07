package neotinkers.bridge.shell;

import cpw.mods.jarhandling.JarContents;
import neotinkers.bridge.translator.toml.Toml;
import net.neoforged.neoforgespi.ILaunchContext;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFile;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Lets Slime Knights' Mantle load next to Neo Mantle, for mods that need the official one (Ceramics and alike).
 * <p>
 * Both are the mod {@code mantle}, so NeoForge keeps only the one with the higher version, which is Neo Mantle, and a
 * mod built against official Mantle then crashes on a missing class. When the mods folder has both, the official
 * Mantle jar and every mod that depends on it are rewritten by {@link MantleRelocator} into {@value
 * MantleRelocator#TO_ID}, cached under .cache/legacybridge/official-mantle, and added in place of the originals,
 * which are marked located so ModsFolderLocator skips them. Neo Tinkers', Neo Mantle and Tinkers addons are never
 * touched and keep using Neo Mantle.
 * <p>
 * A mod counts as depending on official Mantle when its neoforge.mods.toml names mantle as a dependency, it does not
 * require tconstruct (Tinkers addons belong to Neo Mantle), and the version range it asks for accepts the official
 * Mantle that is installed (a mod built for Neo Mantle asks for a Neo Mantle version).
 * <p>
 * Never throws out of {@link #run}: if official Mantle cannot be rewritten nothing is changed and NeoForge behaves
 * as it did before, with a warning that says why.
 */
final class OfficialMantle {
    private static final Logger LOG = LoggerFactory.getLogger("NeoTinkersBridge");
    static final String CACHE_DIR = "official-mantle";
    private static final Pattern HEX16 = Pattern.compile("[0-9a-f]{16}");

    private OfficialMantle() {
    }

    /** One [[mods]] entry. */
    record Mod(String id, String version, String displayName) {
    }

    /** One dependency entry of any [[dependencies.x]] table. */
    record Dependency(String modId, String type, String versionRange) {
        boolean counts() {
            return !type.equals("incompatible") && !type.equals("discouraged");
        }
    }

    /** A jar with a NeoForge mods toml. */
    record ModJar(Path path, List<Mod> mods, List<Dependency> dependencies) {
        String fileName() {
            return path.getFileName().toString();
        }

        boolean provides(String id) {
            return mods.stream().anyMatch(m -> m.id().equals(id));
        }

        Mod mod(String id) {
            return mods.stream().filter(m -> m.id().equals(id)).findFirst().orElse(null);
        }

        String displayName() {
            return mods.isEmpty() || mods.get(0).displayName() == null ? fileName() : mods.get(0).displayName();
        }
    }

    /**
     * What one launch moves aside.
     *
     * @param official   official Mantle jars (normally one)
     * @param dependents mods that use official Mantle, in mods folder order
     * @param neoMantle  true when Neo Mantle is in the mods folder too
     */
    record Plan(List<ModJar> official, List<ModJar> dependents, boolean neoMantle) {
        boolean active() {
            return neoMantle && !official.isEmpty();
        }
    }

    /** Runs the whole step for the candidate phase. Returns the original jars it took over (for logging and tests). */
    static List<Path> run(ILaunchContext context, IDiscoveryPipeline pipeline, Path modsDir, Path gameDir) {
        Plan plan;
        try {
            plan = scan(modsDir, context::isLocated);
        } catch (Throwable t) {
            LOG.warn("Neo Tinkers': could not look for Slime Knights' Mantle in the mods folder", t);
            return List.of();
        }
        if (!plan.active()) {
            if (!plan.official().isEmpty()) {
                LOG.info("Neo Tinkers': Slime Knights' Mantle is installed but Neo Mantle is not in the mods folder, so it is left to NeoForge");
            }
            return List.of();
        }
        return apply(plan, gameDir.resolve(".cache").resolve("legacybridge").resolve(CACHE_DIR), pipeline, context);
    }

    /** Reads the mods folder the way ModsFolderLocator lists it. Jars without a readable NeoForge toml are ignored. */
    static Plan scan(Path modsDir, Predicate<Path> alreadyLocated) throws IOException {
        List<ModJar> jars = new ArrayList<>();
        if (!Files.isDirectory(modsDir)) {
            return new Plan(List.of(), List.of(), false);
        }
        List<Path> files;
        try (Stream<Path> s = Files.list(modsDir)) {
            files = s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList();
        }
        for (Path p : files) {
            if (Files.isRegularFile(p) && !alreadyLocated.test(p)) {
                ModJar jar = read(p);
                if (jar != null) {
                    jars.add(jar);
                }
            }
        }
        return plan(jars);
    }

    /** Decides from the tomls alone. */
    static Plan plan(List<ModJar> jars) {
        List<ModJar> official = new ArrayList<>();
        boolean neo = false;
        for (ModJar j : jars) {
            Mod m = j.mod(MantleRelocator.FROM_ID);
            if (m != null) {
                if (isNeoMantle(m)) {
                    neo = true;
                } else {
                    official.add(j);
                }
            }
        }
        List<ModJar> dependents = new ArrayList<>();
        if (!official.isEmpty()) {
            String officialVersion = official.get(0).mod(MantleRelocator.FROM_ID).version();
            for (ModJar j : jars) {
                if (usesOfficialMantle(j, officialVersion)) {
                    dependents.add(j);
                }
            }
        }
        return new Plan(List.copyOf(official), List.copyOf(dependents), neo);
    }

    /** Neo Mantle says so in its display name, and its version carries the fork number (1.21.1-1.21.0-v1.28). */
    static boolean isNeoMantle(Mod m) {
        String name = m.displayName() == null ? "" : m.displayName().toLowerCase(Locale.ROOT);
        String version = m.version() == null ? "" : m.version();
        return name.contains("neo mantle") || version.matches(".*-v\\d.*");
    }

    static boolean usesOfficialMantle(ModJar j, String officialVersion) {
        if (j.provides(MantleRelocator.FROM_ID) || j.provides("tconstruct")) {
            return false;
        }
        boolean mantle = false;
        for (Dependency d : j.dependencies()) {
            if (d.modId().equals("tconstruct") && d.type().equals("required")) {
                return false; // a Tinkers addon: it belongs to Neo Tinkers' and Neo Mantle
            }
            if (d.modId().equals(MantleRelocator.FROM_ID) && d.counts()) {
                if (!accepts(d.versionRange(), officialVersion)) {
                    return false; // asks for a version only Neo Mantle has
                }
                mantle = true;
            }
        }
        return mantle;
    }

    /** True when the Maven range accepts the version, and whenever either cannot be read. */
    static boolean accepts(String range, String version) {
        if (range == null || range.isBlank() || range.trim().equals("*") || version == null) {
            return true;
        }
        try {
            return org.apache.maven.artifact.versioning.VersionRange.createFromVersionSpec(range.trim())
                    .containsVersion(new org.apache.maven.artifact.versioning.DefaultArtifactVersion(version));
        } catch (Exception | LinkageError e) {
            return true;
        }
    }

    /** Reads META-INF/neoforge.mods.toml, or null when the jar has none or it is not valid TOML. */
    static ModJar read(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry e = zip.getEntry("META-INF/neoforge.mods.toml");
            if (e == null) {
                return null;
            }
            String text;
            try (InputStream in = zip.getInputStream(e)) {
                text = new String(in.readNBytes(1 << 20), StandardCharsets.UTF_8);
            }
            return parse(jar, text);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    static ModJar parse(Path jar, String toml) {
        Map<String, Object> t;
        try {
            t = Toml.parse(toml);
        } catch (Toml.TomlException e) {
            return null;
        }
        List<Mod> mods = new ArrayList<>();
        if (t.get("mods") instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof Map<?, ?> m && m.get("modId") instanceof String id) {
                    mods.add(new Mod(id.trim(), str(m.get("version")), str(m.get("displayName"))));
                }
            }
        }
        List<Dependency> deps = new ArrayList<>();
        if (t.get("dependencies") instanceof Map<?, ?> all) {
            for (Object v : all.values()) {
                if (v instanceof List<?> list) {
                    for (Object o : list) {
                        if (o instanceof Map<?, ?> m && m.get("modId") instanceof String id) {
                            String type = str(m.get("type"));
                            if (type == null) {
                                type = Boolean.FALSE.equals(m.get("mandatory")) ? "optional" : "required";
                            }
                            deps.add(new Dependency(id.trim(), type.trim().toLowerCase(Locale.ROOT), str(m.get("versionRange"))));
                        }
                    }
                }
            }
        }
        return new ModJar(jar, List.copyOf(mods), List.copyOf(deps));
    }

    private static String str(Object o) {
        return o instanceof String s ? s : null;
    }

    /**
     * Rewrites (or takes from the cache) official Mantle first and then each mod that uses it, adds each rewritten jar
     * and marks its original located. If official Mantle fails nothing is taken over. A mod that fails is left out
     * with a warning instead of loading against Neo Mantle, where it would crash.
     */
    static List<Path> apply(Plan plan, Path cacheDir, IDiscoveryPipeline pipeline, ILaunchContext context) {
        List<Path> taken = new ArrayList<>();
        Set<String> keep = new HashSet<>();
        String mantleNames = String.join(", ", plan.official().stream().map(ModJar::fileName).toList());
        for (ModJar j : plan.official()) {
            try {
                Path moved = moved(j, cacheDir, keep);
                add(pipeline, moved);
                context.addLocated(j.path());
                taken.add(j.path());
            } catch (Throwable t) {
                LOG.error("Neo Tinkers': Slime Knights' Mantle ({}) could not be moved aside, so it is left to NeoForge", j.fileName(), t);
                pipeline.addIssue(net.neoforged.fml.ModLoadingIssue.warning(ShellText.officialMantleFailed(j.fileName(),
                        plan.dependents().stream().map(ModJar::displayName).toList(), t)).withCause(t));
                return taken;
            }
        }
        List<String> names = new ArrayList<>();
        for (ModJar j : plan.dependents()) {
            try {
                Path moved = moved(j, cacheDir, keep);
                add(pipeline, moved);
                names.add(j.displayName());
            } catch (Throwable t) {
                LOG.error("Neo Tinkers': {} could not be moved next to Slime Knights' Mantle, so it is left out", j.fileName(), t);
                pipeline.addIssue(net.neoforged.fml.ModLoadingIssue.warning(ShellText.mantleDependentLeftOut(j.displayName(), j.fileName(), t)).withCause(t));
            }
            // either way the original stays out: next to Neo Mantle it would crash on a missing Mantle class
            context.addLocated(j.path());
            taken.add(j.path());
        }
        LOG.info("Neo Tinkers': Slime Knights' Mantle ({}) loads as {} next to Neo Mantle, with {} mod(s) that use it: {}",
                mantleNames, MantleRelocator.TO_ID, names.size(), names.isEmpty() ? "none" : String.join(", ", names));
        prune(cacheDir, keep);
        return taken;
    }

    /** The rewritten jar for this input, from the cache when it is there. */
    static Path moved(ModJar j, Path cacheDir, Set<String> keep) throws IOException {
        byte[] bytes = Files.readAllBytes(j.path());
        String key = sha256(bytes, MantleRelocator.VERSION).substring(0, 16);
        keep.add(key);
        Path out = cacheDir.resolve(key).resolve(j.fileName());
        if (Files.isRegularFile(out) && Files.size(out) > 0) {
            return out;
        }
        byte[] moved = MantleRelocator.relocateJar(bytes, j.displayName() + " (" + j.fileName() + ")");
        Files.createDirectories(out.getParent());
        Path tmp = Files.createTempFile(out.getParent(), "moving", ".tmp");
        try {
            Files.write(tmp, moved);
            Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(tmp);
        }
        return out;
    }

    private static void add(IDiscoveryPipeline pipeline, Path jar) {
        IModFile f = pipeline.readModFile(JarContents.of(jar), ModFileDiscoveryAttributes.DEFAULT);
        if (f == null) {
            throw new IllegalStateException("NeoForge did not accept " + jar);
        }
        if (!pipeline.addModFile(f)) {
            throw new IllegalStateException("NeoForge did not add " + jar);
        }
    }

    /** Removes cache folders of jars that are no longer installed (folder names are 16 hex digits, nothing else is touched). */
    private static void prune(Path cacheDir, Set<String> keep) {
        try (Stream<Path> s = Files.list(cacheDir)) {
            for (Path p : s.toList()) {
                String n = p.getFileName().toString();
                if (Files.isDirectory(p) && HEX16.matcher(n).matches() && !keep.contains(n)) {
                    try (Stream<Path> files = Files.list(p)) {
                        for (Path f : files.toList()) {
                            Files.deleteIfExists(f);
                        }
                    }
                    Files.deleteIfExists(p);
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.debug("Neo Tinkers': could not clean {}", cacheDir, e);
        }
    }

    static String sha256(byte[] data, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt.getBytes(StandardCharsets.UTF_8));
            md.update((byte) 0);
            return HexFormat.of().formatHex(md.digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
