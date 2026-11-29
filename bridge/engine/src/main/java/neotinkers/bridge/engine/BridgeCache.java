package neotinkers.bridge.engine;

import neotinkers.bridge.translator.toml.Toml;
import neotinkers.bridge.translator.toml.TomlWriter;
import neotinkers.bridge.translator.util.Hashing;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipFile;

/**
 * .cache/legacybridge below the game directory: translated jars keyed by source SHA-256, target fingerprint and
 * translator version, one report per claimed addon, and the state of the previous launch (what was loaded, which
 * warnings were shown). Writes go to a temporary file first and are then moved into place atomically.
 */
public final class BridgeCache {
    private final Path dir;

    public BridgeCache(Path gameDir) {
        this.dir = gameDir.resolve(".cache").resolve("legacybridge");
    }

    public Path dir() {
        return dir;
    }

    /** Cache key: SHA-256 over the source jar hash, the target fingerprint and the translator version. */
    public static String key(String sourceSha256, String targetFingerprint, String translatorVersion) {
        return Hashing.sha256((sourceSha256 + "|" + targetFingerprint + "|" + translatorVersion).getBytes(StandardCharsets.UTF_8));
    }

    /** Where the translated copy of a jar with this key lives. */
    public Path translatedJar(String sourceFileName, String key) {
        String base = sourceFileName.toLowerCase(Locale.ROOT).endsWith(".jar") ? sourceFileName.substring(0, sourceFileName.length() - 4) : sourceFileName;
        return dir.resolve("addons").resolve(sanitize(base) + "-bridge-" + key.substring(0, 16) + ".jar");
    }

    /** A cached translation is reused when it exists and still opens as a zip file. */
    public static boolean usable(Path jar) {
        if (!Files.isRegularFile(jar)) {
            return false;
        }
        try (ZipFile z = new ZipFile(jar.toFile())) {
            return z.getEntry("META-INF/neoforge.mods.toml") != null;
        } catch (IOException e) {
            return false;
        }
    }

    public Path reportFile(String sourceFileName) {
        return dir.resolve("reports").resolve(sanitize(sourceFileName) + ".txt");
    }

    public Path stateFile() {
        return dir.resolve("state.toml");
    }

    public static void writeAtomic(Path target, byte[] data) throws IOException {
        Files.createDirectories(target.getParent());
        Path tmp = Files.createTempFile(target.getParent(), target.getFileName().toString(), ".tmp");
        try {
            Files.write(tmp, data);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** What the previous launch loaded (mod id to display name) and the signature of the warnings it showed. */
    public record State(Map<String, String> loaded, String warningSignature) {
        public static final State EMPTY = new State(Map.of(), "");
    }

    public State readState() {
        Path f = stateFile();
        if (!Files.isRegularFile(f)) {
            return State.EMPTY;
        }
        try {
            Map<String, Object> t = Toml.parse(Files.readString(f, StandardCharsets.UTF_8));
            Map<String, String> loaded = new LinkedHashMap<>();
            if (t.get("loaded") instanceof Map<?, ?> m) {
                for (Map.Entry<?, ?> e : m.entrySet()) {
                    loaded.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
                }
            }
            return new State(loaded, t.get("warnings") instanceof String s ? s : "");
        } catch (IOException | Toml.TomlException | RuntimeException e) {
            return State.EMPTY;
        }
    }

    public void writeState(State s) throws IOException {
        TomlWriter w = new TomlWriter()
                .comment("Neo Tinkers' addon bridge: state of the last launch. Safe to delete.")
                .kv("warnings", s.warningSignature())
                .blank()
                .table("loaded");
        for (Map.Entry<String, String> e : s.loaded().entrySet()) {
            w.kv(e.getKey(), e.getValue());
        }
        writeAtomic(stateFile(), w.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** Signature of a set of warnings: order independent. */
    public static String signature(List<String> warnings) {
        List<String> sorted = new ArrayList<>(warnings);
        sorted.sort(String::compareTo);
        return Hashing.sha256(String.join("\n", sorted).getBytes(StandardCharsets.UTF_8));
    }

    static String sanitize(String s) {
        return s.replaceAll("[^A-Za-z0-9._+-]", "_");
    }
}
