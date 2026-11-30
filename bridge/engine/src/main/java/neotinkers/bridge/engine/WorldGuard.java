package neotinkers.bridge.engine;

import neotinkers.bridge.shell.ShellText;
import neotinkers.bridge.translator.toml.Toml;
import neotinkers.bridge.translator.toml.TomlWriter;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Backs up a world before it opens without bridged addons it has content from. NeoForge writes the mods of the last save
 * into level.dat ({@code fml.LoadingModList}); a world that lists a bridged addon which is not loaded now loses that addon's
 * blocks and items the moment it opens, without any question asked. Such a world is zipped to
 * {@code backups/neotinkers-bridge/} first, once per saved state of the world. Runs before any world can open (mod
 * discovery); every failure only costs the backup and is reported.
 */
final class WorldGuard {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    /** A world that would lose content: its folder and the missing mod ids. */
    record AtRisk(Path world, Set<String> missing) {
    }

    private WorldGuard() {
    }

    /**
     * @param watched   mod ids of bridged addons (claimed now, loaded last time, or switched off by the crash guard)
     * @param loadedNow every mod id loaded in this launch, native and bridged
     * @param names     display names by mod id, for the messages
     * @return warnings, one per backed up (or failed) world
     */
    static List<String> run(Path gameDir, boolean dedicatedServer, Set<String> watched, Set<String> loadedNow,
                            Map<String, String> names, Path cacheDir, List<String> log) {
        List<String> warnings = new ArrayList<>();
        if (watched.isEmpty()) {
            return warnings;
        }
        Path seenFile = cacheDir.resolve("backups.toml");
        Map<String, String> seen = readSeen(seenFile);
        boolean changed = false;
        for (Path world : worlds(gameDir, dedicatedServer)) {
            try {
                Path levelDat = world.resolve("level.dat");
                Set<String> mods = savedMods(levelDat);
                Set<String> missing = new TreeSet<>();
                for (String id : mods) {
                    if (watched.contains(id) && !loadedNow.contains(id)) {
                        missing.add(id);
                    }
                }
                if (missing.isEmpty()) {
                    continue;
                }
                String state = Files.getLastModifiedTime(levelDat).toMillis() + ":" + Files.size(levelDat) + ":" + String.join(",", missing);
                String id = world.toAbsolutePath().normalize().toString();
                if (state.equals(seen.get(id))) {
                    log.add("world guard: " + world.getFileName() + " was already backed up in this state");
                    continue;
                }
                List<String> missingNames = missing.stream().map(m -> names.getOrDefault(m, m)).toList();
                Path zip = backup(gameDir, world);
                seen.put(id, state);
                changed = true;
                String shown = gameDir.relativize(zip).toString().replace('\\', '/');
                log.add("world guard: backed up " + world.getFileName() + " to " + shown + " (missing " + missing + ")");
                warnings.add(ShellText.safe("The world \"" + world.getFileName() + "\" has blocks or items from " + join(missingNames)
                        + ", which " + (missing.size() == 1 ? "is" : "are") + " not loaded now, and opening it removes them. "
                        + "The addon bridge backed it up first to " + shown + "."));
            } catch (Exception | LinkageError | StackOverflowError e) {
                log.add("world guard: could not back up " + world + ": " + e);
                warnings.add(ShellText.safe("The world \"" + world.getFileName() + "\" may have blocks or items from addons that are not "
                        + "loaded now, and the addon bridge could not back it up (" + e.getClass().getSimpleName() + "). "
                        + "Copy the world folder yourself before you open it."));
            }
        }
        if (changed) {
            writeSeen(seenFile, seen, log);
        }
        return warnings;
    }

    /** Client: every folder in saves/. Dedicated server: the level-name of server.properties. */
    static List<Path> worlds(Path gameDir, boolean dedicatedServer) {
        List<Path> out = new ArrayList<>();
        if (dedicatedServer) {
            String name = "world";
            Path props = gameDir.resolve("server.properties");
            if (Files.isRegularFile(props)) {
                Properties p = new Properties();
                try (InputStream in = Files.newInputStream(props)) {
                    p.load(in);
                    name = p.getProperty("level-name", "world").trim();
                } catch (IOException | IllegalArgumentException ignored) {
                    // default name
                }
            }
            Path w = gameDir.resolve(name.isEmpty() ? "world" : name);
            if (Files.isRegularFile(w.resolve("level.dat"))) {
                out.add(w);
            }
        } else {
            Path saves = gameDir.resolve("saves");
            if (Files.isDirectory(saves)) {
                try (Stream<Path> s = Files.list(saves)) {
                    s.filter(p -> Files.isRegularFile(p.resolve("level.dat"))).sorted().forEach(out::add);
                } catch (IOException ignored) {
                    // no worlds
                }
            }
        }
        return out;
    }

    /** Zips the world folder (all but session.lock, which the game holds) into backups/neotinkers-bridge/. */
    static Path backup(Path gameDir, Path world) throws IOException {
        Path dir = gameDir.resolve("backups").resolve("neotinkers-bridge");
        Files.createDirectories(dir);
        String base = world.getFileName().toString().replaceAll("[^A-Za-z0-9._ +-]", "_") + "_" + LocalDateTime.now().format(STAMP);
        Path zip = dir.resolve(base + ".zip");
        for (int i = 2; Files.exists(zip); i++) {
            zip = dir.resolve(base + "_" + i + ".zip");
        }
        Path tmp = dir.resolve(zip.getFileName() + ".part");
        String root = world.getFileName().toString();
        try (OutputStream os = Files.newOutputStream(tmp); ZipOutputStream z = new ZipOutputStream(os);
             Stream<Path> walk = Files.walk(world)) {
            z.setLevel(Deflater.BEST_SPEED);
            for (Path p : (Iterable<Path>) walk.sorted()::iterator) {
                if (!Files.isRegularFile(p) || p.getFileName().toString().equals("session.lock")) {
                    continue;
                }
                String rel = world.relativize(p).toString().replace('\\', '/');
                z.putNextEntry(new ZipEntry(root + "/" + rel));
                Files.copy(p, z);
                z.closeEntry();
            }
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(tmp);
            throw e;
        }
        Files.move(tmp, zip);
        return zip;
    }

    // ---- level.dat ----

    /** Mod ids NeoForge recorded in level.dat at the last save ({@code fml.LoadingModList[].ModId}); empty if none. */
    static Set<String> savedMods(Path levelDat) throws IOException {
        Set<String> out = new TreeSet<>();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(levelDat))))) {
            if (in.readByte() != 10) {
                return out;
            }
            in.readUTF();
            Object root = read(in, 10, 0);
            if (root instanceof Map<?, ?> r && r.get("fml") instanceof Map<?, ?> fml && fml.get("LoadingModList") instanceof List<?> list) {
                for (Object o : list) {
                    if (o instanceof Map<?, ?> m && m.get("ModId") instanceof String id) {
                        out.add(id);
                    }
                }
            }
        }
        return out;
    }

    /**
     * Reads one NBT payload. Only compounds, lists and strings are kept (that is all the mod list needs); everything else is
     * skipped. {@code Data} (the world settings, by far the biggest part) is skipped as a whole.
     */
    private static Object read(DataInputStream in, int type, int depth) throws IOException {
        if (depth > 64) {
            throw new IOException("level.dat nests too deep");
        }
        switch (type) {
            case 1 -> in.skipNBytes(1);
            case 2 -> in.skipNBytes(2);
            case 3, 5 -> in.skipNBytes(4);
            case 4, 6 -> in.skipNBytes(8);
            case 7 -> in.skipNBytes(length(in));
            case 8 -> {
                return in.readUTF();
            }
            case 9 -> {
                int elem = in.readUnsignedByte();
                int n = in.readInt();
                List<Object> list = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    Object o = read(in, elem, depth + 1);
                    if (o != null) {
                        list.add(o);
                    }
                }
                return list;
            }
            case 10 -> {
                Map<String, Object> m = new LinkedHashMap<>();
                while (true) {
                    int t = in.readUnsignedByte();
                    if (t == 0) {
                        return m;
                    }
                    String name = in.readUTF();
                    Object o = read(in, t, depth + 1);
                    if (o != null && !(depth == 0 && name.equals("Data"))) {
                        m.put(name, o);
                    }
                }
            }
            case 11 -> in.skipNBytes(4L * length(in));
            case 12 -> in.skipNBytes(8L * length(in));
            default -> throw new IOException("unknown NBT tag " + type);
        }
        return null;
    }

    private static int length(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0) {
            throw new EOFException("negative NBT length");
        }
        return n;
    }

    // ---- what was backed up ----

    private static Map<String, String> readSeen(Path f) {
        Map<String, String> out = new LinkedHashMap<>();
        try {
            if (Files.isRegularFile(f) && Toml.parse(Files.readString(f, StandardCharsets.UTF_8)).get("worlds") instanceof Map<?, ?> m) {
                m.forEach((k, v) -> out.put(String.valueOf(k), String.valueOf(v)));
            }
        } catch (IOException | RuntimeException | Toml.TomlException ignored) {
            // forget and back up again
        }
        return out;
    }

    private static void writeSeen(Path f, Map<String, String> seen, List<String> log) {
        TomlWriter w = new TomlWriter()
                .comment("Neo Tinkers' addon bridge: worlds backed up because they would lose addon content, and in which state. Safe to delete.")
                .blank().table("worlds");
        seen.forEach(w::kv);
        try {
            BridgeCache.writeAtomic(f, w.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            log.add("world guard: could not write " + f + ": " + e);
        }
    }

    private static String join(Collection<String> names) {
        List<String> l = new ArrayList<>(names);
        return l.size() == 1 ? l.get(0) : String.join(", ", l.subList(0, l.size() - 1)) + " and " + l.get(l.size() - 1);
    }
}
