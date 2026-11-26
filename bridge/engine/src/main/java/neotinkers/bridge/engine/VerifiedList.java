package neotinkers.bridge.engine;

import neotinkers.bridge.translator.toml.Toml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Addons tested in game on client and server, keyed by the SHA-256 of the original jar. The mod id, version and
 * file name in each entry are for humans; only the hash decides.
 */
public final class VerifiedList {
    public static final String RESOURCE = "neotinkers/bridge/engine/verified.toml";

    public record Entry(String sha256, String modId, String version, String file) {
    }

    private final Map<String, Entry> bySha;

    public VerifiedList(Map<String, Entry> bySha) {
        this.bySha = Map.copyOf(bySha);
    }

    public static VerifiedList empty() {
        return new VerifiedList(Map.of());
    }

    public boolean contains(String sha256) {
        return sha256 != null && bySha.containsKey(sha256.toLowerCase(Locale.ROOT));
    }

    public int size() {
        return bySha.size();
    }

    public static VerifiedList parse(String text) throws Toml.TomlException {
        Map<String, Entry> out = new LinkedHashMap<>();
        Object addons = Toml.parse(text).get("addon");
        if (addons instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof Map<?, ?> m && m.get("sha256") instanceof String sha) {
                    String key = sha.trim().toLowerCase(Locale.ROOT);
                    out.put(key, new Entry(key, str(m.get("modId")), str(m.get("version")), str(m.get("file"))));
                }
            }
        }
        return new VerifiedList(out);
    }

    /** Reads the list shipped in the engine jar. */
    public static VerifiedList load(ClassLoader loader) throws IOException, Toml.TomlException {
        try (InputStream in = loader.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IOException(RESOURCE + " is missing from the engine jar");
            }
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
