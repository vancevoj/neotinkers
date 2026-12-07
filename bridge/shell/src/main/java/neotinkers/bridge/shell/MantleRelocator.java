package neotinkers.bridge.shell;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Moves Slime Knights' Mantle, and the mods built against it, out of Neo Mantle's way. Both mods are called
 * {@code mantle}, use the package {@code slimeknights.mantle} and register their content under the {@code mantle}
 * namespace, so NeoForge can only ever load one of them, and Neo Tinkers' needs Neo Mantle. This rewrites a jar so
 * that every one of those names becomes {@value #TO_ID}: the package in class files (through the constant pool, so
 * class references, descriptors, annotations and string constants all move together), the mod ID and the namespace
 * in strings, resource folders and JSON, and the dependency in neoforge.mods.toml. Mantle and its mods are rewritten
 * with the same rules, so they keep matching each other and none of them sees Neo Mantle.
 * <p>
 * Pure: bytes in, bytes out, no file system and no FML. Never runs code from the jar.
 */
final class MantleRelocator {
    /** Part of the cache key: bump whenever the output of this class changes. */
    static final String VERSION = "1";
    static final String FROM_ID = "mantle";
    static final String TO_ID = "mantle_official";
    private static final String FROM_PACKAGE = "slimeknights/mantle";
    private static final String TO_PACKAGE = "slimeknights/" + TO_ID;
    private static final String FROM_DOTTED = "slimeknights.mantle";
    private static final String TO_DOTTED = "slimeknights." + TO_ID;
    /** Manifest attribute that marks a rewritten jar (and says what it was). */
    static final String MANIFEST_MARK = "NeoTinkers-Moved-Aside";

    /** A namespaced ID in the mantle namespace inside text: mantle:x, #mantle:x, never neomantle:x or a.mantle:x. */
    private static final Pattern TEXT_ID = Pattern.compile("(?<![A-Za-z0-9_.\\-/])mantle:");
    /** The mod ID or namespace as a whole JSON string. */
    private static final Pattern JSON_ID = Pattern.compile("\"mantle\"");
    /** modId = "mantle" in neoforge.mods.toml, either quote style. */
    private static final Pattern TOML_MOD_ID = Pattern.compile("(modId\\s*=\\s*)([\"'])mantle\\2");
    /** [[dependencies.mantle]], [modproperties.mantle] and alike. */
    private static final Pattern TOML_TABLE = Pattern.compile("(?m)^(\\s*\\[\\[?\\s*[A-Za-z0-9_\\-]+\\.)([\"']?)mantle\\2(\\s*]]?)");
    /** "key": "value" in a flat lang file. */
    private static final Pattern LANG_PAIR = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern LANG_FILE = Pattern.compile("assets/[^/]+/lang/[^/]+\\.json");
    private static final Pattern VERSIONED = Pattern.compile("(META-INF/versions/\\d+/)(.*)");

    private MantleRelocator() {
    }

    /**
     * New value of a constant pool string. Class names and descriptors move to the new package; the mod ID and
     * namespace move as a whole string ("mantle"), as the start of an ID ("mantle:x", "#mantle:x") and as the start
     * of a Mantle resource folder ("mantle/fluid_texture"). Anything else stays as it is, including translation keys
     * such as "command.mantle.tag.empty", which both Mantles define with the same text.
     */
    static String mapConstant(String s) {
        String out;
        if (s.equals(FROM_ID)) {
            out = TO_ID;
        } else if (s.startsWith(FROM_ID + ":")) {
            out = TO_ID + s.substring(FROM_ID.length());
        } else if (s.startsWith("#" + FROM_ID + ":")) {
            out = "#" + TO_ID + s.substring(FROM_ID.length() + 1);
        } else if (s.startsWith(FROM_ID + "/")) {
            out = TO_ID + s.substring(FROM_ID.length());
        } else {
            out = s;
        }
        return mapPackages(out);
    }

    /** Moves class and package names in internal (slimeknights/mantle/X) and dotted (slimeknights.mantle.X) form. */
    static String mapPackages(String s) {
        if (s.indexOf("slimeknights") < 0) {
            return s;
        }
        if (s.equals(FROM_PACKAGE)) {
            return TO_PACKAGE;
        }
        if (s.equals(FROM_DOTTED)) {
            return TO_DOTTED;
        }
        return s.replace(FROM_PACKAGE + "/", TO_PACKAGE + "/").replace(FROM_DOTTED + ".", TO_DOTTED + ".");
    }

    /** New path of a jar entry, or null to drop it (signature files, which no longer match). */
    static String mapPath(String name) {
        String upper = name.toUpperCase(Locale.ROOT);
        if (upper.startsWith("META-INF/") && name.indexOf('/', 9) < 0
                && (upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC") || upper.startsWith("META-INF/SIG-"))) {
            return null;
        }
        Matcher v = VERSIONED.matcher(name);
        if (v.matches()) {
            return v.group(1) + mapPath(v.group(2));
        }
        if (name.startsWith(FROM_PACKAGE + "/")) {
            return TO_PACKAGE + name.substring(FROM_PACKAGE.length());
        }
        if (name.startsWith("META-INF/services/")) {
            return "META-INF/services/" + mapPackages(name.substring("META-INF/services/".length()));
        }
        if (name.startsWith("assets/") || name.startsWith("data/")) {
            String[] p = name.split("/", -1);
            if (p.length >= 2 && p[1].equals(FROM_ID)) {
                p[1] = TO_ID;
            }
            // Mantle reads its own files from a "mantle" folder in every namespace (mantle/fluid_texture and alike)
            if (p.length >= 4 && p[2].equals(FROM_ID)) {
                p[2] = TO_ID;
            }
            return String.join("/", p);
        }
        return name;
    }

    /** Rewrites a class file's constant pool with {@link #mapConstant}; everything after it is copied byte for byte. */
    static byte[] relocateClass(byte[] in) throws IOException {
        DataInputStream din = new DataInputStream(new ByteArrayInputStream(in));
        ByteArrayOutputStream bos = new ByteArrayOutputStream(in.length + 256);
        DataOutputStream out = new DataOutputStream(bos);
        int magic = din.readInt();
        if (magic != 0xCAFEBABE) {
            throw new IOException("not a class file");
        }
        out.writeInt(magic);
        out.writeShort(din.readUnsignedShort()); // minor
        out.writeShort(din.readUnsignedShort()); // major
        int count = din.readUnsignedShort();
        out.writeShort(count);
        for (int i = 1; i < count; i++) {
            int tag = din.readUnsignedByte();
            out.writeByte(tag);
            switch (tag) {
                case 1 -> out.writeUTF(mapConstant(din.readUTF())); // modified UTF-8, as class files use it
                case 3, 4 -> out.writeInt(din.readInt());
                case 5, 6 -> {
                    out.writeLong(din.readLong());
                    i++; // long and double take two slots
                }
                case 7, 8, 16, 19, 20 -> out.writeShort(din.readUnsignedShort());
                case 9, 10, 11, 12, 17, 18 -> out.writeInt(din.readInt());
                case 15 -> {
                    out.writeByte(din.readUnsignedByte());
                    out.writeShort(din.readUnsignedShort());
                }
                default -> throw new IOException("unknown constant pool tag " + tag + " at entry " + i);
            }
        }
        din.transferTo(out);
        out.flush();
        return bos.toByteArray();
    }

    /** Rewrites a text resource: IDs in the mantle namespace, class names and, in JSON, the namespace as a whole string. */
    static String relocateText(String name, String text) {
        String out = TEXT_ID.matcher(text).replaceAll(TO_ID + ":");
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".json") || lower.endsWith(".mcmeta")) {
            out = JSON_ID.matcher(out).replaceAll("\"" + TO_ID + "\"");
        }
        out = mapPackages(out);
        if (LANG_FILE.matcher(name).matches()) {
            out = addMovedLangKeys(out);
        }
        return out;
    }

    /**
     * Translation keys made from a registry ID (block.mantle.x, fluid_type.mantle.x) follow the new namespace, while
     * keys written out in code (command.mantle.x) do not, so the lang file keeps every key and gets a copy of each key
     * with ".mantle." under ".mantle_official." too.
     */
    static String addMovedLangKeys(String json) {
        Map<String, String> pairs = new LinkedHashMap<>();
        Matcher m = LANG_PAIR.matcher(json);
        while (m.find()) {
            pairs.putIfAbsent(m.group(1), m.group(2));
        }
        StringBuilder extra = new StringBuilder();
        for (Map.Entry<String, String> e : pairs.entrySet()) {
            String key = e.getKey();
            if (key.contains("." + FROM_ID + ".")) {
                String moved = key.replace("." + FROM_ID + ".", "." + TO_ID + ".");
                if (!pairs.containsKey(moved)) {
                    extra.append(",\n  \"").append(moved).append("\": \"").append(e.getValue()).append('"');
                }
            }
        }
        if (extra.length() == 0) {
            return json;
        }
        int end = json.lastIndexOf('}');
        if (end < 0 || pairs.isEmpty()) {
            return json;
        }
        return json.substring(0, end).stripTrailing() + extra + "\n}\n";
    }

    /** Rewrites neoforge.mods.toml: the mod ID where Mantle declares itself and where its mods depend on it. */
    static String relocateModsToml(String toml) {
        String out = TOML_MOD_ID.matcher(toml).replaceAll("$1$2" + TO_ID + "$2");
        return TOML_TABLE.matcher(out).replaceAll("$1$2" + TO_ID + "$2$3");
    }

    private static boolean isText(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".json") || n.endsWith(".mcmeta") || n.endsWith(".cfg") || n.endsWith(".txt") || n.endsWith(".properties")
                || n.endsWith(".fsh") || n.endsWith(".vsh") || n.endsWith(".glsl") || n.startsWith("meta-inf/services/");
    }

    /**
     * Rewrites a whole jar. {@code what} names the jar in the manifest mark. Entries keep their order; directories
     * and binary files are copied as they are (nested jar-in-jar libraries included).
     */
    static byte[] relocateJar(byte[] jar, String what) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(jar.length + (jar.length >> 4));
        java.util.Set<String> written = new java.util.HashSet<>();
        try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(jar)); ZipOutputStream zout = new ZipOutputStream(bos)) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                String name = e.getName();
                String target = mapPath(name);
                if (target == null || !written.add(target)) {
                    continue;
                }
                byte[] data = e.isDirectory() ? new byte[0] : readAll(zin);
                if (!e.isDirectory()) {
                    if (name.equals("META-INF/MANIFEST.MF")) {
                        data = relocateManifest(data, what);
                    } else if (name.equals("META-INF/neoforge.mods.toml")) {
                        data = relocateModsToml(new String(data, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
                    } else if (name.endsWith(".class")) {
                        data = relocateClass(data);
                    } else if (isText(name)) {
                        data = relocateText(name, new String(data, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
                    }
                }
                ZipEntry o = new ZipEntry(target);
                o.setTime(e.getTime());
                if (e.isDirectory() || e.getMethod() == ZipEntry.STORED) {
                    // stored entries (nested jars) stay stored, as FML's jar-in-jar reader prefers them
                    CRC32 crc = new CRC32();
                    crc.update(data);
                    o.setMethod(ZipEntry.STORED);
                    o.setSize(data.length);
                    o.setCompressedSize(data.length);
                    o.setCrc(crc.getValue());
                }
                zout.putNextEntry(o);
                zout.write(data);
                zout.closeEntry();
            }
        }
        return bos.toByteArray();
    }

    /** Keeps the main attributes (per entry digests no longer match), maps a module name and adds the mark. */
    static byte[] relocateManifest(byte[] data, String what) throws IOException {
        Manifest in = new Manifest(new ByteArrayInputStream(data));
        Manifest out = new Manifest();
        for (Map.Entry<Object, Object> e : in.getMainAttributes().entrySet()) {
            String value = String.valueOf(e.getValue());
            if (e.getKey().toString().equalsIgnoreCase("Automatic-Module-Name")) {
                value = value.equals(FROM_ID) ? TO_ID : mapPackages(value.replace('.', '/')).replace('/', '.');
            }
            out.getMainAttributes().put(e.getKey(), value);
        }
        out.getMainAttributes().putIfAbsent(Attributes.Name.MANIFEST_VERSION, "1.0");
        out.getMainAttributes().putValue(MANIFEST_MARK, ShellText.safe(what) + ", renamed from " + FROM_ID + " to " + TO_ID + " by Neo Tinkers' (relocator " + VERSION + ")");
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        out.write(bos);
        return bos.toByteArray();
    }

    private static byte[] readAll(InputStream in) throws IOException {
        return in.readAllBytes();
    }
}
