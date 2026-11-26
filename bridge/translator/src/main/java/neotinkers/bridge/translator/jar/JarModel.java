package neotinkers.bridge.translator.jar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import neotinkers.bridge.translator.toml.Toml;
import neotinkers.bridge.translator.util.Hashing;
import neotinkers.bridge.translator.util.Json;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * In-memory model of an addon jar, read as zip data only (nothing is ever loaded or executed).
 * Holds every entry so later stages (remapping, data translation, jar writing) work on the same snapshot.
 */
public final class JarModel {
    public static final String MODS_TOML = "META-INF/mods.toml";
    public static final String NEO_MODS_TOML = "META-INF/neoforge.mods.toml";
    public static final String AT_PATH = "META-INF/accesstransformer.cfg";
    public static final String COREMODS = "META-INF/coremods.json";

    private final String fileName;
    private final String sha256;
    private final Map<String, byte[]> entries;
    private final Map<String, String> manifest;
    private final ModsToml modsToml;
    private final String modsTomlError;
    private final List<String> mixinConfigNames;
    private final Map<String, MixinConfig> mixinConfigs = new LinkedHashMap<>();
    private final Map<String, JsonObject> refmaps = new LinkedHashMap<>();
    private final AccessTransformer accessTransformer;
    private final List<NestedJar> nestedJars = new ArrayList<>();
    private final Map<String, List<String>> services = new LinkedHashMap<>();
    private final boolean neoForgeMetadata;

    private JarModel(String fileName, byte[] bytes, Map<String, byte[]> entries, int depth) {
        this.fileName = fileName;
        this.sha256 = Hashing.sha256(bytes);
        this.entries = entries;
        this.manifest = readManifest(entries.get("META-INF/MANIFEST.MF"));

        ModsToml toml = null;
        String err = null;
        byte[] t = entries.get(MODS_TOML);
        if (t != null) {
            try {
                toml = new ModsToml(Toml.parse(new String(t, StandardCharsets.UTF_8)));
            } catch (Toml.TomlException e) {
                err = e.getMessage();
            }
        }
        this.modsToml = toml;
        this.modsTomlError = err;
        this.neoForgeMetadata = entries.containsKey(NEO_MODS_TOML);

        Set<String> mix = new LinkedHashSet<>();
        String mf = manifest.get("MixinConfigs");
        if (mf != null) {
            for (String s : mf.split(",")) {
                if (!s.isBlank()) {
                    mix.add(s.trim());
                }
            }
        }
        if (toml != null) {
            mix.addAll(toml.mixinConfigs());
        }
        this.mixinConfigNames = List.copyOf(mix);
        for (String name : mixinConfigNames) {
            byte[] b = entries.get(name);
            mixinConfigs.put(name, new MixinConfig(name, b == null ? null : Json.parseObject(b).orElse(null)));
        }
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            if (e.getKey().endsWith("refmap.json")) {
                refmaps.put(e.getKey(), Json.parseObject(e.getValue()).orElse(new JsonObject()));
            }
        }
        for (MixinConfig c : mixinConfigs.values()) {
            String rm = c.refmap();
            if (rm != null && !refmaps.containsKey(rm) && entries.containsKey(rm)) {
                refmaps.put(rm, Json.parseObject(entries.get(rm)).orElse(new JsonObject()));
            }
        }
        byte[] at = entries.get(AT_PATH);
        this.accessTransformer = at == null ? null : new AccessTransformer(new String(at, StandardCharsets.UTF_8));

        Map<String, String> jijIds = jarJarIdentifiers(entries.get("META-INF/jarjar/metadata.json"));
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            String n = e.getKey();
            if (n.startsWith("META-INF/jarjar/") && n.endsWith(".jar")) {
                JarModel inner = null;
                String error = null;
                if (depth < 2) {
                    try {
                        inner = fromBytes(n.substring(n.lastIndexOf('/') + 1), e.getValue(), depth + 1);
                    } catch (IOException ex) {
                        error = ex.getMessage();
                    }
                }
                nestedJars.add(new NestedJar(n, jijIds.get(n), inner, error));
            } else if (n.startsWith("META-INF/services/") && !n.endsWith("/")) {
                List<String> impls = new ArrayList<>();
                for (String l : new String(e.getValue(), StandardCharsets.UTF_8).split("\r?\n")) {
                    String s = l.replaceAll("#.*", "").trim();
                    if (!s.isEmpty()) {
                        impls.add(s);
                    }
                }
                services.put(n.substring("META-INF/services/".length()), impls);
            }
        }
    }

    /** Reads a jar from disk. */
    public static JarModel read(Path jar) throws IOException {
        byte[] bytes = Files.readAllBytes(jar);
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipFile zf = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry ze = en.nextElement();
                if (ze.isDirectory() || entries.containsKey(ze.getName())) {
                    continue;
                }
                try (InputStream in = zf.getInputStream(ze)) {
                    entries.put(ze.getName(), in.readAllBytes());
                }
            }
        }
        return new JarModel(jar.getFileName().toString(), bytes, entries, 0);
    }

    /** Reads a jar held in memory (also used for jar-in-jar). */
    public static JarModel fromBytes(String fileName, byte[] bytes) throws IOException {
        return fromBytes(fileName, bytes, 0);
    }

    private static JarModel fromBytes(String fileName, byte[] bytes, int depth) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry ze;
            while ((ze = zin.getNextEntry()) != null) {
                if (!ze.isDirectory() && !entries.containsKey(ze.getName())) {
                    entries.put(ze.getName(), zin.readAllBytes());
                }
            }
        }
        if (entries.isEmpty()) {
            throw new IOException("not a zip file or empty: " + fileName);
        }
        return new JarModel(fileName, bytes, entries, depth);
    }

    private static Map<String, String> readManifest(byte[] b) {
        Map<String, String> out = new LinkedHashMap<>();
        if (b == null) {
            return out;
        }
        try {
            Manifest m = new Manifest(new ByteArrayInputStream(b));
            for (Map.Entry<Object, Object> e : m.getMainAttributes().entrySet()) {
                out.put(((Attributes.Name) e.getKey()).toString(), String.valueOf(e.getValue()));
            }
        } catch (IOException | RuntimeException e) {
            // broken manifest: treat as absent
        }
        return out;
    }

    private static Map<String, String> jarJarIdentifiers(byte[] meta) {
        Map<String, String> out = new LinkedHashMap<>();
        if (meta == null) {
            return out;
        }
        JsonObject o = Json.parseObject(meta).orElse(null);
        JsonArray jars = Json.array(o, "jars");
        if (jars == null) {
            return out;
        }
        for (JsonElement e : jars) {
            if (!e.isJsonObject()) {
                continue;
            }
            JsonObject j = e.getAsJsonObject();
            String path = Json.str(j, "path");
            JsonObject id = Json.obj(j, "identifier");
            JsonObject ver = Json.obj(j, "version");
            if (path != null && id != null) {
                String v = ver == null ? null : Json.str(ver, "artifactVersion");
                out.put(path, Json.str(id, "group") + ":" + Json.str(id, "artifact") + (v == null ? "" : ":" + v));
            }
        }
        return out;
    }

    public String fileName() {
        return fileName;
    }

    public String sha256() {
        return sha256;
    }

    public Map<String, byte[]> entries() {
        return Collections.unmodifiableMap(entries);
    }

    public byte[] entry(String name) {
        return entries.get(name);
    }

    public Map<String, String> manifest() {
        return Collections.unmodifiableMap(manifest);
    }

    /** Parsed mods.toml, null when absent or unparseable (see {@link #modsTomlError()}). */
    public ModsToml modsToml() {
        return modsToml;
    }

    public String modsTomlError() {
        return modsTomlError;
    }

    public boolean hasModsToml() {
        return entries.containsKey(MODS_TOML);
    }

    /** True when the jar already carries NeoForge metadata (not a legacy Forge jar). */
    public boolean hasNeoForgeMetadata() {
        return neoForgeMetadata;
    }

    public List<String> modIds() {
        return modsToml == null ? List.of() : modsToml.modIds();
    }

    /** Mixin config names from the manifest {@code MixinConfigs} attribute plus any {@code [[mixins]]} entries. */
    public List<String> mixinConfigNames() {
        return mixinConfigNames;
    }

    public Map<String, MixinConfig> mixinConfigs() {
        return Collections.unmodifiableMap(mixinConfigs);
    }

    public Map<String, JsonObject> refmaps() {
        return Collections.unmodifiableMap(refmaps);
    }

    public AccessTransformer accessTransformer() {
        return accessTransformer;
    }

    public boolean hasCoremods() {
        return entries.containsKey(COREMODS);
    }

    public List<NestedJar> nestedJars() {
        return Collections.unmodifiableList(nestedJars);
    }

    public Map<String, List<String>> services() {
        return Collections.unmodifiableMap(services);
    }

    /** Class entry names outside META-INF, excluding module-info and package-info. */
    public List<String> classEntries() {
        List<String> out = new ArrayList<>();
        for (String n : entries.keySet()) {
            if (n.endsWith(".class") && !n.startsWith("META-INF/") && !n.endsWith("module-info.class")
                    && !n.endsWith("package-info.class")) {
                out.add(n);
            }
        }
        return out;
    }

    /** Every {@code .class} entry outside META-INF (the survey's class count, package-info included). */
    public int classCountRaw() {
        int n = 0;
        for (String e : entries.keySet()) {
            if (e.endsWith(".class") && !e.startsWith("META-INF/")) {
                n++;
            }
        }
        return n;
    }

    public List<String> dataFiles() {
        return prefixed("data/");
    }

    public List<String> assetFiles() {
        return prefixed("assets/");
    }

    private List<String> prefixed(String p) {
        List<String> out = new ArrayList<>();
        for (String n : entries.keySet()) {
            if (n.startsWith(p) && !n.endsWith("/")) {
                out.add(n);
            }
        }
        return out;
    }

    /** A jar-in-jar entry; {@code model} is null when it could not be read. */
    public record NestedJar(String path, String identifier, JarModel model, String error) {
        /** True when the nested jar is itself a Forge mod (needs translation too). */
        public boolean isForgeMod() {
            return model != null && model.hasModsToml() && !model.hasNeoForgeMetadata();
        }
    }
}
