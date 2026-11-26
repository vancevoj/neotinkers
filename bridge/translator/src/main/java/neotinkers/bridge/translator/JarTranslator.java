package neotinkers.bridge.translator;

import neotinkers.bridge.translator.data.DataTranslator;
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

    public record TranslatedJar(Map<String, byte[]> entries, List<String> notes) {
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

    public TranslatedJar translate(JarModel jar, TargetVersions versions) {
        AddonRemapper.Result r = remapper.remap(jar);
        MetadataTranslator.Result meta = metadata.translate(jar, versions);
        DataTranslator.Result d = data.translate(jar);
        Map<String, byte[]> out = new LinkedHashMap<>();
        Map<String, byte[]> classBytes = new LinkedHashMap<>();
        for (RemappedClass rc : r.classes().values()) {
            classBytes.put(rc.name() + ".class", rc.toBytes());
        }
        for (Map.Entry<String, byte[]> e : jar.entries().entrySet()) {
            String n = e.getKey();
            if (n.equals(JarModel.MODS_TOML) || isSignature(n) || n.startsWith("data/") || n.startsWith("assets/")) {
                continue;
            }
            if (classBytes.containsKey(n)) {
                out.put(n, classBytes.get(n));
            } else if (r.refmaps().containsKey(n)) {
                out.put(n, neotinkers.bridge.translator.util.Json.pretty(r.refmaps().get(n)).getBytes(StandardCharsets.UTF_8));
            } else if (n.equals(JarModel.AT_PATH) && r.accessTransformerText() != null) {
                out.put(n, r.accessTransformerText().getBytes(StandardCharsets.UTF_8));
            } else {
                out.put(n, e.getValue());
            }
        }
        out.putAll(d.files());
        if (meta.toml() != null) {
            out.put(JarModel.NEO_MODS_TOML, meta.toml().getBytes(StandardCharsets.UTF_8));
        }
        return new TranslatedJar(out, meta.notes());
    }

    private static boolean isSignature(String n) {
        return n.startsWith("META-INF/") && (n.endsWith(".SF") || n.endsWith(".RSA") || n.endsWith(".DSA") || n.endsWith(".EC"));
    }
}
