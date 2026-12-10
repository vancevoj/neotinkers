package neotinkers.bridge.translator;

import neotinkers.bridge.translator.data.DataTranslator;
import neotinkers.bridge.translator.data.JsonThingsRules;
import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.meta.MetadataTranslator;
import neotinkers.bridge.translator.meta.TargetVersions;
import neotinkers.bridge.translator.remap.AddonRemapper;
import neotinkers.bridge.translator.remap.RemappedClass;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds the translated jar contents: remapped classes, refmaps and AT, a synthesized neoforge.mods.toml and the
 * translated data. This is what the P2 bridge caches; P1 only uses it in tests. Jar-in-jar entries are copied
 * unchanged (translating nested Forge mods is P2 work).
 */
public final class JarTranslator {
    private final AddonRemapper remapper;
    private final MetadataTranslator metadata;
    private final DataTranslator data;

    public JarTranslator(AddonRemapper remapper, MetadataTranslator metadata, DataTranslator data) {
        this.remapper = remapper;
        this.metadata = metadata;
        this.data = data;
    }

    /**
     * @param notes   metadata translation notes
     * @param dropped data files left out because they could not be translated (old path and reason)
     * @param data    the full data translation result (issues, statistics)
     */
    public record TranslatedJar(Map<String, byte[]> entries, List<String> notes, List<String> dropped, DataTranslator.Result data) {
        /** Writes the entries as a stored-timestamp zip (stable bytes for identical input). */
        public byte[] toZip() throws IOException {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (ZipOutputStream zos = new ZipOutputStream(bos)) {
                for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                    ZipEntry ze = new ZipEntry(e.getKey());
                    ze.setTime(315532800000L);
                    zos.putNextEntry(ze);
                    zos.write(e.getValue());
                    zos.closeEntry();
                }
            }
            return bos.toByteArray();
        }
    }

    /**
     * @param metadata            metadata options (description note, lowcodefml for class-less jars)
     * @param dropUntranslatable  leave out data files the translator could not convert instead of copying them
     */
    public record Options(MetadataTranslator.Options metadata, boolean dropUntranslatable) {
        public static final Options DEFAULT = new Options(MetadataTranslator.Options.DEFAULT, false);
    }

    public TranslatedJar translate(JarModel jar, TargetVersions versions) {
        return translate(jar, versions, Options.DEFAULT);
    }

    public TranslatedJar translate(JarModel jar, TargetVersions versions, Options options) {
        AddonRemapper.Result r = remapper.remap(jar);
        MetadataTranslator.Result meta = metadata.translate(jar, versions, options.metadata());
        DataTranslator.Result d = data.translate(jar);
        List<String> dropped = new java.util.ArrayList<>();
        Map<String, byte[]> out = new LinkedHashMap<>();
        Map<String, byte[]> classBytes = new LinkedHashMap<>();
        for (RemappedClass rc : r.classes().values()) {
            classBytes.put(rc.name() + ".class", rc.toBytes());
        }
        Map<String, byte[]> things = new LinkedHashMap<>();
        // packs the addon ships inside its jar and adds itself (AddPackFindersEvent): translated like its own data and assets
        Map<String, Map<String, byte[]>> nestedPacks = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> e : jar.entries().entrySet()) {
            String n = e.getKey();
            if (n.equals(JarModel.MODS_TOML) || isSignature(n) || n.startsWith("data/") || n.startsWith("assets/")) {
                continue;
            }
            java.util.regex.Matcher nested = NESTED_PACK.matcher(n);
            if (nested.matches()) {
                nestedPacks.computeIfAbsent(nested.group(1), k -> new LinkedHashMap<>()).put(nested.group(2), e.getValue());
                continue;
            }
            if (classBytes.containsKey(n)) {
                out.put(n, classBytes.get(n));
            } else if (n.equals("pack.mcmeta")) {
                out.put(n, packMeta(e.getValue()));
            } else if (r.refmaps().containsKey(n)) {
                out.put(n, neotinkers.bridge.translator.util.Json.pretty(r.refmaps().get(n)).getBytes(StandardCharsets.UTF_8));
            } else if (n.equals(JarModel.AT_PATH) && r.accessTransformerText() != null) {
                out.put(n, r.accessTransformerText().getBytes(StandardCharsets.UTF_8));
            } else if (JsonThingsRules.isThing(n)) {
                things.put(n, e.getValue());
            } else {
                out.put(n, e.getValue());
            }
        }
        out.putAll(JsonThingsRules.translateAll(things));
        Map<String, byte[]> dataFiles = new LinkedHashMap<>(d.files());
        if (options.dropUntranslatable()) {
            for (DataTranslator.Issue i : d.untranslatable()) {
                String newPath = d.pathChanges().getOrDefault(i.path(), i.path());
                if (dataFiles.remove(newPath) != null) {
                    dropped.add(i.path() + ": " + i.message());
                }
            }
        }
        out.putAll(dataFiles);
        for (Map.Entry<String, Map<String, byte[]>> pack : nestedPacks.entrySet()) {
            Map<String, byte[]> files = new LinkedHashMap<>(pack.getValue());
            byte[] packMeta = files.remove("pack.mcmeta");
            DataTranslator.Result nd = data.translate(files);
            Map<String, byte[]> nestedFiles = new LinkedHashMap<>(nd.files());
            if (options.dropUntranslatable()) {
                for (DataTranslator.Issue i : nd.untranslatable()) {
                    String newPath = nd.pathChanges().getOrDefault(i.path(), i.path());
                    if (nestedFiles.remove(newPath) != null) {
                        dropped.add(pack.getKey() + i.path() + ": " + i.message());
                    }
                }
            }
            for (Map.Entry<String, byte[]> f : nestedFiles.entrySet()) {
                out.put(pack.getKey() + f.getKey(), f.getValue());
            }
            if (packMeta != null) {
                // the addon creates these packs itself: vanilla needs a format, the 1.21.1 one for the pack type
                out.put(pack.getKey() + "pack.mcmeta", nestedPackMeta(packMeta, pack.getKey().startsWith("datapacks/") ? 48 : 34));
            }
        }
        if (meta.toml() != null) {
            out.put(JarModel.NEO_MODS_TOML, meta.toml().getBytes(StandardCharsets.UTF_8));
        }
        return new TranslatedJar(out, meta.notes(), dropped, d);
    }

    /**
     * 1.20.1 packs declare pack_format 15; NeoForge 1.21.1 flags that as an old pack. Without a format NeoForge
     * treats a mod pack as compatible (ResourcePackLoader.readMeta), so only the description is kept.
     */
    static byte[] packMeta(byte[] original) {
        String description = "";
        com.google.gson.JsonObject o = neotinkers.bridge.translator.util.Json.parseObject(original).orElse(null);
        com.google.gson.JsonObject pack = neotinkers.bridge.translator.util.Json.obj(o, "pack");
        com.google.gson.JsonObject out = new com.google.gson.JsonObject();
        com.google.gson.JsonObject p = new com.google.gson.JsonObject();
        if (pack != null && pack.has("description")) {
            p.add("description", pack.get("description"));
        } else {
            p.addProperty("description", description);
        }
        out.add("pack", p);
        return neotinkers.bridge.translator.util.Json.pretty(out).getBytes(StandardCharsets.UTF_8);
    }

    /** A file of a pack nested in the jar: {@code datapacks/<name>/data/...}, {@code resourcepacks/<name>/assets/...} and their pack.mcmeta */
    static final java.util.regex.Pattern NESTED_PACK = java.util.regex.Pattern.compile("^((?:datapacks|resourcepacks)/[^/]+/)(data/.+|assets/.+|pack\\.mcmeta)$");

    /** pack.mcmeta of a nested pack: its description with the pack format of Minecraft 1.21.1 */
    static byte[] nestedPackMeta(byte[] original, int format) {
        com.google.gson.JsonObject o = neotinkers.bridge.translator.util.Json.parseObject(original).orElse(new com.google.gson.JsonObject());
        com.google.gson.JsonObject pack = neotinkers.bridge.translator.util.Json.obj(o, "pack");
        com.google.gson.JsonObject p = new com.google.gson.JsonObject();
        p.add("description", pack != null && pack.has("description") ? pack.get("description") : new com.google.gson.JsonPrimitive(""));
        p.addProperty("pack_format", format);
        com.google.gson.JsonObject out = new com.google.gson.JsonObject();
        out.add("pack", p);
        return neotinkers.bridge.translator.util.Json.pretty(out).getBytes(StandardCharsets.UTF_8);
    }

    private static boolean isSignature(String n) {
        return n.startsWith("META-INF/") && (n.endsWith(".SF") || n.endsWith(".RSA") || n.endsWith(".DSA") || n.endsWith(".EC"));
    }
}
