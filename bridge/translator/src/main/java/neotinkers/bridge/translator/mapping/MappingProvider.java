package neotinkers.bridge.translator.mapping;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import neotinkers.bridge.translator.util.Hashing;
import neotinkers.bridge.translator.util.Json;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Builds the Forge 1.20.1 SRG to Mojang member table on demand and caches it in a caller supplied directory.
 * <p>
 * Approved decision: Mojang's mapping file is never shipped. It is downloaded on the player's (or developer's)
 * machine on first use from Mojang's official piston-meta manifest, checked against the SHA1 Mojang publishes
 * (and against pinned values, the 1.20.1 files are immutable), joined with the MCPConfig 1.20.1 SRG table,
 * and only the joined table plus a stamp of the source hashes is kept. A cache whose stamp matches is reused.
 * <p>
 * Instances are cheap and hold no global state; give each consumer its own cache dir or share one.
 */
public final class MappingProvider {
    public static final String MC_VERSION = "1.20.1";
    public static final URI VERSION_MANIFEST = URI.create("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json");
    public static final String MCP_CONFIG_VERSION = "1.20.1-20230612.114412";
    public static final URI MCP_CONFIG = URI.create("https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/"
            + MCP_CONFIG_VERSION + "/mcp_config-" + MCP_CONFIG_VERSION + ".zip");

    /** Pinned hashes of the immutable 1.20.1 inputs (the same values Mojang and Forge publish). */
    public static final String CLIENT_SHA1 = "6c48521eed01fe2e8ecdadbd5ae348415f3c47da";
    public static final String SERVER_SHA1 = "0b4dba049482496c507b2387a73a913230ebbd76";
    public static final String MCP_SHA1 = "c7d29380ddb38becad7c0819b5b325e43bca23f0";
    private static final int FORMAT = 2;

    static final String CLIENT_FILE = "client.txt";
    static final String SERVER_FILE = "server.txt";
    static final String MCP_FILE = "mcp_config-" + MCP_CONFIG_VERSION + ".zip";

    /** Where the three inputs come from and the hashes they must have. {@link #OFFICIAL} in production. */
    public record Sources(URI versionManifest, URI mcpConfig, String clientSha1, String serverSha1, String mcpSha1) {
        public static final Sources OFFICIAL = new Sources(VERSION_MANIFEST, MCP_CONFIG, CLIENT_SHA1, SERVER_SHA1, MCP_SHA1);
    }

    private final Path cacheDir;
    private final Downloader downloader;
    private final Path seedDir;
    private final Sources sources;
    private final List<String> events = new ArrayList<>();
    private SrgTable table;

    /**
     * @param cacheDir   directory for the joined table, its stamp and the raw downloads; created if missing
     * @param downloader transport, {@link Downloader#http()} normally
     * @param seedDir    optional directory holding already downloaded {@code client.txt}, {@code server.txt}
     *                   and the MCPConfig zip (checked against the pinned hashes); may be null
     */
    public MappingProvider(Path cacheDir, Downloader downloader, Path seedDir) {
        this(cacheDir, downloader, seedDir, Sources.OFFICIAL);
    }

    public MappingProvider(Path cacheDir, Downloader downloader, Path seedDir, Sources sources) {
        this.cacheDir = cacheDir.resolve("mappings-" + MC_VERSION);
        this.downloader = downloader;
        this.seedDir = seedDir;
        this.sources = sources;
    }

    /** Returns the table, building it on first use. */
    public synchronized SrgTable get() throws IOException {
        if (table == null) {
            table = loadCached();
            if (table == null) {
                table = build();
            }
        }
        return table;
    }

    /** Human readable log of what happened (cache hit, downloads, seeds), for reports. */
    public synchronized List<String> events() {
        return Collections.unmodifiableList(new ArrayList<>(events));
    }

    public Path tableFile() {
        return cacheDir.resolve("srg2moj.tsv");
    }

    private Path stampFile() {
        return cacheDir.resolve("srg2moj.stamp");
    }

    private SrgTable loadCached() {
        Path tsv = tableFile();
        Path stamp = stampFile();
        if (!Files.isRegularFile(tsv) || !Files.isRegularFile(stamp)) {
            return null;
        }
        try {
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(stamp, StandardCharsets.UTF_8)) {
                p.load(r);
            }
            byte[] data = Files.readAllBytes(tsv);
            if (!String.valueOf(FORMAT).equals(p.getProperty("format"))
                    || !sources.clientSha1().equals(p.getProperty("client_sha1"))
                    || !sources.serverSha1().equals(p.getProperty("server_sha1"))
                    || !sources.mcpSha1().equals(p.getProperty("mcp_config_sha1"))
                    || !Hashing.sha1(data).equals(p.getProperty("table_sha1"))) {
                events.add("cached table stamp mismatch, rebuilding");
                return null;
            }
            Map<String, String> m = new HashMap<>(80_000);
            for (String line : new String(data, StandardCharsets.UTF_8).split("\n")) {
                int tab = line.indexOf('\t');
                if (tab > 0) {
                    m.put(line.substring(0, tab), line.substring(tab + 1));
                }
            }
            SrgTable.Stats stats = new SrgTable.Stats(Integer.parseInt(p.getProperty("classes", "0")),
                    Integer.parseInt(p.getProperty("member_ids", "0")),
                    Integer.parseInt(p.getProperty("without_mojang_name", "0")),
                    Integer.parseInt(p.getProperty("ambiguous", "0")), List.of(), "cache");
            events.add("reused cached table " + tsv + " (" + m.size() + " names)");
            return new SrgTable(m, stats);
        } catch (IOException | RuntimeException e) {
            events.add("cached table unreadable (" + e.getMessage() + "), rebuilding");
            return null;
        }
    }

    private SrgTable build() throws IOException {
        Files.createDirectories(cacheDir.resolve("downloads"));
        byte[] client = obtain(CLIENT_FILE, sources.clientSha1(), MojangSource.CLIENT);
        byte[] server = obtain(SERVER_FILE, sources.serverSha1(), MojangSource.SERVER);
        byte[] mcp = obtain(MCP_FILE, sources.mcpSha1(), null);
        String tsrg = readZipEntry(mcp, "config/joined.tsrg");
        SrgTable t = SrgJoiner.join(new StringReader(tsrg), List.of(
                new InputStreamReader(new ByteArrayInputStream(client), StandardCharsets.UTF_8),
                new InputStreamReader(new ByteArrayInputStream(server), StandardCharsets.UTF_8)));
        writeCache(t);
        SrgTable.Stats s = t.stats();
        events.add("built table: classes=" + s.classes() + " srg_member_ids=" + s.memberIds()
                + " without_mojang_name=" + s.withoutMojangName() + " ambiguous=" + s.ambiguous());
        return t;
    }

    private enum MojangSource {
        CLIENT("client_mappings", "client.txt"), SERVER("server_mappings", "server.txt");

        final String key;
        final String file;

        MojangSource(String key, String file) {
            this.key = key;
            this.file = file;
        }
    }

    /** Cached download, else seed dir, else network; every path is hash checked. */
    private byte[] obtain(String file, String sha1, MojangSource mojang) throws IOException {
        Path cached = cacheDir.resolve("downloads").resolve(file);
        if (Files.isRegularFile(cached)) {
            byte[] b = Files.readAllBytes(cached);
            if (sha1.equals(Hashing.sha1(b))) {
                events.add("using cached download " + file);
                return b;
            }
        }
        if (seedDir != null) {
            Path seeded = seedDir.resolve(file);
            if (Files.isRegularFile(seeded)) {
                byte[] b = Files.readAllBytes(seeded);
                if (sha1.equals(Hashing.sha1(b))) {
                    events.add("using seeded " + seeded);
                    writeAtomic(cached, b);
                    return b;
                }
                events.add("ignoring seeded " + seeded + ": SHA1 mismatch");
            }
        }
        byte[] b = mojang != null ? downloadMojang(mojang, sha1) : downloader.fetch(sources.mcpConfig());
        String got = Hashing.sha1(b);
        if (!sha1.equals(got)) {
            throw new IOException(file + ": SHA1 " + got + " does not match expected " + sha1);
        }
        events.add("downloaded " + file + " (" + b.length + " bytes, SHA1 verified)");
        writeAtomic(cached, b);
        return b;
    }

    /** Resolves the mapping URL through the official manifest and checks the SHA1 and size Mojang publishes. */
    private byte[] downloadMojang(MojangSource src, String pinned) throws IOException {
        URI url;
        long size = -1;
        try {
            JsonObject manifest = Json.parseObject(downloader.fetch(sources.versionManifest()))
                    .orElseThrow(() -> new IOException("version manifest is not JSON"));
            JsonObject version = null;
            JsonArray versions = Json.array(manifest, "versions");
            if (versions != null) {
                for (JsonElement e : versions) {
                    if (e.isJsonObject() && MC_VERSION.equals(Json.str(e.getAsJsonObject(), "id"))) {
                        version = e.getAsJsonObject();
                    }
                }
            }
            if (version == null) {
                throw new IOException("version " + MC_VERSION + " not in manifest");
            }
            byte[] vjson = downloader.fetch(URI.create(Json.str(version, "url")));
            String vsha = Json.str(version, "sha1");
            if (vsha != null && !vsha.equals(Hashing.sha1(vjson))) {
                throw new IOException("version json SHA1 mismatch");
            }
            JsonObject dl = Json.obj(Json.parseObject(vjson).orElseThrow(() -> new IOException("bad version json")), "downloads");
            JsonObject m = Json.obj(dl, src.key);
            if (m == null) {
                throw new IOException("no " + src.key + " in version json");
            }
            String published = Json.str(m, "sha1");
            if (!pinned.equals(published)) {
                throw new IOException(src.key + ": Mojang publishes SHA1 " + published + ", expected " + pinned);
            }
            url = URI.create(Json.str(m, "url"));
            size = m.has("size") ? m.get("size").getAsLong() : -1;
            events.add("resolved " + src.key + " via piston-meta, published SHA1 " + published);
        } catch (IOException | RuntimeException e) {
            // piston-data objects are content addressed by SHA1, so the pinned URL is equivalent
            url = URI.create("https://piston-data.mojang.com/v1/objects/" + pinned + "/" + src.file);
            events.add("manifest lookup failed (" + e.getMessage() + "), using content addressed URL");
        }
        byte[] b = downloader.fetch(url);
        if (size >= 0 && b.length != size) {
            throw new IOException(src.file + ": size " + b.length + " does not match published " + size);
        }
        return b;
    }

    private static String readZipEntry(byte[] zip, String name) throws IOException {
        try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                if (e.getName().equals(name)) {
                    return new String(zin.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new IOException(name + " not found in MCPConfig zip");
    }

    private void writeCache(SrgTable t) throws IOException {
        StringBuilder sb = new StringBuilder(t.size() * 24);
        for (Map.Entry<String, String> e : new TreeMap<>(t.asMap()).entrySet()) {
            sb.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        }
        byte[] data = sb.toString().getBytes(StandardCharsets.UTF_8);
        writeAtomic(tableFile(), data);
        SrgTable.Stats s = t.stats();
        Properties p = new Properties();
        p.setProperty("format", String.valueOf(FORMAT));
        p.setProperty("minecraft", MC_VERSION);
        p.setProperty("mcp_config", MCP_CONFIG_VERSION);
        p.setProperty("client_sha1", sources.clientSha1());
        p.setProperty("server_sha1", sources.serverSha1());
        p.setProperty("mcp_config_sha1", sources.mcpSha1());
        p.setProperty("table_sha1", Hashing.sha1(data));
        p.setProperty("classes", String.valueOf(s.classes()));
        p.setProperty("member_ids", String.valueOf(s.memberIds()));
        p.setProperty("without_mojang_name", String.valueOf(s.withoutMojangName()));
        p.setProperty("ambiguous", String.valueOf(s.ambiguous()));
        StringWriter w = new StringWriter();
        p.store(w, "Neo Tinkers' Addon Bridge: SRG 1.20.1 to Mojang table, built locally, never redistributed");
        writeAtomic(stampFile(), w.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void writeAtomic(Path target, byte[] data) throws IOException {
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

    /** Opens a table directly from the three source streams (tests, tools). */
    public static SrgTable joinStreams(InputStream tsrg, InputStream client, InputStream server) throws IOException {
        return SrgJoiner.join(new InputStreamReader(tsrg, StandardCharsets.UTF_8), List.of(
                new InputStreamReader(client, StandardCharsets.UTF_8), new InputStreamReader(server, StandardCharsets.UTF_8)));
    }
}
