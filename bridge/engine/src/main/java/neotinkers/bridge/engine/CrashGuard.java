package neotinkers.bridge.engine;

import neotinkers.bridge.shell.ShellText;
import neotinkers.bridge.translator.toml.Toml;
import neotinkers.bridge.translator.toml.TomlWriter;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The crash guard: an addon that crashed the game is switched off on the next start, so Neo Tinkers' and every other addon
 * keep working.
 * <ol>
 *   <li>Every launch that loads addons writes a journal ({@code guard.toml}): its start time and, per loaded addon, the cache
 *       key, mod ids and translated jar.</li>
 *   <li>At exit a shutdown hook dumps NeoForge's loading errors ({@code guard-errors.txt}); a startup failure is in no crash
 *       report. Crash reports Minecraft writes are read as they are.</li>
 *   <li>The next start reads the evidence of the journal's launch and switches off the addons it points at
 *       ({@code quarantine.toml}). An addon is blamed only when its own code is in the failing stack (topmost of its frames in
 *       the deepest cause first), its mixin is named, or NeoForge names its mod; a crash without addon code changes nothing.</li>
 * </ol>
 * Entries are keyed by the cache key (addon jar, Neo Tinkers', NeoForge, Neo Mantle, bridge build, code mode), so any update
 * tries the addon again. Everything here is best effort: no failure of the guard ever stops the game.
 */
final class CrashGuard {
    /** An addon the journal's launch loaded. */
    record Addon(String key, String file, String name, List<String> modIds, Path translated) {
    }

    /** A blamed addon and why, in words for the warning screen and the quarantine file. */
    record Blame(Addon addon, String why, String evidence) {
    }

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    /** Crash reports larger than this are only read up to it (the cause is at the top). */
    private static final int REPORT_LIMIT = 1 << 20;
    private static final Pattern FRAME = Pattern.compile("^\\s*at\\s+(?:\\S+/)?([\\w$.]+)\\.([\\w$<>\\-]+)\\(");
    private static final Pattern CLASS_TOKEN = Pattern.compile("[A-Za-z_$][\\w$]*(?:[./][A-Za-z_$][\\w$]*)+");
    private static final Pattern FROM_MOD = Pattern.compile("from mod ([a-z0-9_.\\-]+)");

    private final Path dir;
    private final Path gameDir;

    CrashGuard(Path cacheDir, Path gameDir) {
        this.dir = cacheDir;
        this.gameDir = gameDir;
    }

    Path journalFile() {
        return dir.resolve("guard.toml");
    }

    Path errorsFile() {
        return dir.resolve("guard-errors.txt");
    }

    Path quarantineFile() {
        return dir.resolve("quarantine.toml");
    }

    // ---- this launch ----

    /** Writes the journal of this launch; an empty list removes it (nothing to guard). */
    void writeJournal(long launchMillis, List<Addon> addons) throws IOException {
        Files.deleteIfExists(errorsFile());
        if (addons.isEmpty()) {
            Files.deleteIfExists(journalFile());
            return;
        }
        TomlWriter w = new TomlWriter()
                .comment("Neo Tinkers' addon bridge: addons of the running launch, for the crash guard. Safe to delete.")
                .kv("launch", Long.toString(launchMillis));
        for (Addon a : addons) {
            w.blank().table("addons." + TomlWriter.key(a.key()))
                    .kv("file", a.file())
                    .kv("name", a.name())
                    .kv("ids", a.modIds())
                    .kv("jar", a.translated() == null ? "" : a.translated().toString());
        }
        BridgeCache.writeAtomic(journalFile(), w.toString().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Registers the exit dump of loading errors. {@code errors} supplies them as text blocks (one per error, a
     * {@link #issueBlock} each); it is NeoForge's list in game and a stub in tests.
     */
    void installExitDump(long launchMillis, Supplier<List<String>> errors) {
        Path file = errorsFile();
        Thread t = new Thread(() -> {
            try {
                List<String> blocks = errors.get();
                if (blocks != null && !blocks.isEmpty()) {
                    BridgeCache.writeAtomic(file, (launchMillis + "\n" + String.join("", blocks)).getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
                // the game is exiting; the guard never adds a failure of its own
            }
        }, "Neo Tinkers' addon bridge crash guard");
        t.setDaemon(false);
        Runtime.getRuntime().addShutdownHook(t);
    }

    /** One loading error as text: header, the mod and file NeoForge named, the cause with its stack. */
    static String issueBlock(String key, Object args, String modId, Path file, Throwable cause) {
        StringBuilder sb = new StringBuilder("== issue ").append(key).append(' ').append(args).append('\n');
        if (modId != null) {
            sb.append("mod ").append(modId).append('\n');
        }
        if (file != null) {
            sb.append("file ").append(file).append('\n');
        }
        if (cause != null) {
            StringWriter sw = new StringWriter();
            cause.printStackTrace(new PrintWriter(sw));
            sb.append(sw);
        }
        return sb.append('\n').toString();
    }

    // ---- the next launch ----

    /**
     * Reads the previous launch's journal and evidence, adds what it blames to the quarantine and returns the new blames.
     * The journal and the error dump are consumed, so the same crash is never read twice.
     */
    List<Blame> review(List<String> log) {
        List<Blame> out = new ArrayList<>();
        Journal prev = readJournal();
        if (prev == null) {
            return out;
        }
        try {
            List<Evidence> evidence = evidence(prev.launchMillis());
            if (!evidence.isEmpty() && !prev.addons().isEmpty()) {
                Index index = Index.of(prev.addons(), log);
                for (Evidence e : evidence) {
                    for (Blame b : blame(e, index)) {
                        if (out.stream().noneMatch(o -> o.addon().key().equals(b.addon().key()))) {
                            out.add(b);
                        }
                    }
                }
                if (out.isEmpty()) {
                    log.add("crash guard: the last launch ended with " + evidence.size()
                            + " error report(s), none of them points at a legacy addon, so nothing is switched off");
                }
            }
            if (!out.isEmpty()) {
                Map<String, Map<String, String>> q = readQuarantine();
                String when = LocalDateTime.now().format(WHEN);
                for (Blame b : out) {
                    Map<String, String> entry = new LinkedHashMap<>();
                    entry.put("file", b.addon().file());
                    entry.put("name", b.addon().name());
                    entry.put("ids", String.join(",", b.addon().modIds()));
                    entry.put("when", when);
                    entry.put("why", b.why());
                    entry.put("evidence", b.evidence());
                    q.put(b.addon().key(), entry);
                    log.add("crash guard: " + b.addon().file() + " is switched off: " + b.why() + " (" + b.evidence() + ")");
                }
                writeQuarantine(q);
            }
        } finally {
            try {
                Files.deleteIfExists(errorsFile());
                Files.deleteIfExists(journalFile());
            } catch (IOException e) {
                log.add("crash guard: could not clear the journal: " + e);
            }
        }
        return out;
    }

    /** Skip reasons for quarantined addons, by cache key. */
    Map<String, String> reasons() {
        Map<String, String> out = new HashMap<>();
        for (Map.Entry<String, Map<String, String>> e : readQuarantine().entrySet()) {
            Map<String, String> v = e.getValue();
            out.put(e.getKey(), reason(v.getOrDefault("when", "?"), v.getOrDefault("why", "?"), v.getOrDefault("evidence", "")));
        }
        return out;
    }

    /** Mod ids of quarantined addons (their content may be in worlds). */
    Set<String> quarantinedIds() {
        Set<String> out = new java.util.TreeSet<>();
        for (Map<String, String> v : readQuarantine().values()) {
            for (String id : v.getOrDefault("ids", "").split(",")) {
                if (!id.isBlank()) {
                    out.add(id.trim());
                }
            }
        }
        return out;
    }

    static String reason(String when, String why, String evidence) {
        return "it crashed the game on " + when + " (" + why + (evidence.isBlank() ? "" : ", see " + evidence)
                + "), so the crash guard switched it off and Neo Tinkers' and your other addons load without it. It is tried again "
                + "when the addon, Neo Tinkers' or NeoForge is updated; to try it sooner, delete .cache/legacybridge/quarantine.toml";
    }

    // ---- evidence ----

    record Evidence(String text, String label, boolean loadingErrors) {
    }

    private List<Evidence> evidence(long since) {
        List<Evidence> out = new ArrayList<>();
        Path errors = errorsFile();
        try {
            if (Files.isRegularFile(errors)) {
                String text = Files.readString(errors, StandardCharsets.UTF_8);
                int nl = text.indexOf('\n');
                if (nl > 0 && text.substring(0, nl).trim().equals(Long.toString(since))) {
                    out.add(new Evidence(text.substring(nl + 1), "the loading errors of that start", true));
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // unreadable dump: no evidence
        }
        Path reports = gameDir.resolve("crash-reports");
        if (Files.isDirectory(reports)) {
            try (Stream<Path> s = Files.list(reports)) {
                List<Path> recent = s.filter(p -> p.getFileName().toString().endsWith(".txt")).filter(p -> {
                    try {
                        return Files.getLastModifiedTime(p).toMillis() >= since;
                    } catch (IOException e) {
                        return false;
                    }
                }).sorted(Comparator.comparing(Path::toString)).limit(5).toList();
                for (Path p : recent) {
                    out.add(new Evidence(readHead(p), "crash-reports/" + p.getFileName(), false));
                }
            } catch (IOException | RuntimeException ignored) {
                // no crash reports to read
            }
        }
        return out;
    }

    private static String readHead(Path p) throws IOException {
        try (var in = Files.newInputStream(p)) {
            return new String(in.readNBytes(REPORT_LIMIT), StandardCharsets.UTF_8);
        }
    }

    // ---- attribution (pure) ----

    /** What the evidence can be matched against: class names, mod ids and jar names of the journal's addons. */
    record Index(Map<String, Addon> classes, Map<String, Addon> modIds, Map<String, Addon> files, Map<String, Addon> resources) {
        static Index of(List<Addon> addons, List<String> log) {
            Map<String, Addon> classes = new HashMap<>();
            Map<String, Addon> ids = new HashMap<>();
            Map<String, Addon> files = new HashMap<>();
            Map<String, Addon> resources = new HashMap<>();
            for (Addon a : addons) {
                a.modIds().forEach(id -> ids.put(id, a));
                files.put(a.file(), a);
                if (a.translated() == null) {
                    continue;
                }
                files.put(a.translated().getFileName().toString(), a);
                try (ZipFile z = new ZipFile(a.translated().toFile())) {
                    z.stream().map(ZipEntry::getName).forEach(n -> {
                        if (n.endsWith(".class") && !n.startsWith("META-INF/")) {
                            classes.put(n.substring(0, n.length() - 6).replace('/', '.'), a);
                        } else if (n.endsWith(".json") && n.indexOf('/') < 0) {
                            resources.put(n, a);
                        }
                    });
                } catch (IOException | RuntimeException e) {
                    log.add("crash guard: could not read " + a.translated() + ": " + e);
                }
            }
            return new Index(classes, ids, files, resources);
        }

        Addon byClass(String dotted) {
            Addon a = classes.get(dotted);
            if (a == null) {
                // lambdas and nested classes the jar has under the outer name
                int cut = dotted.indexOf('$');
                a = cut > 0 ? classes.get(dotted.substring(0, cut)) : null;
            }
            return a;
        }

        /** A mixin handler merged into a game class carries its mod id between dollars: handler$zza000$modid$name. */
        Addon byMethod(String method) {
            if (method.indexOf('$') < 0) {
                return null;
            }
            for (String part : method.split("\\$")) {
                Addon a = modIds.get(part);
                if (a != null) {
                    return a;
                }
            }
            return null;
        }
    }

    /** The addons one piece of evidence points at. A loading error dump can blame several, a crash report one. */
    static List<Blame> blame(Evidence e, Index index) {
        List<Blame> out = new ArrayList<>();
        if (e.loadingErrors()) {
            for (String block : e.text().split("(?m)^== issue ")) {
                if (block.isBlank()) {
                    continue;
                }
                Blame b = blameIssue(block, index, e.label());
                if (b != null && out.stream().noneMatch(o -> o.addon() == b.addon())) {
                    out.add(b);
                }
            }
        } else {
            String head = e.text();
            int cut = head.indexOf("A detailed walkthrough of the error");
            if (cut > 0) {
                head = head.substring(0, cut);
            }
            Blame b = blameTrace(head, index, e.label(), "it crashed");
            if (b != null) {
                out.add(b);
            }
        }
        return out;
    }

    private static Blame blameIssue(String block, Index index, String label) {
        String first = block.lines().findFirst().orElse("");
        for (String line : block.lines().limit(4).toList()) {
            Addon a = null;
            if (line.startsWith("mod ")) {
                a = index.modIds().get(line.substring(4).trim());
            } else if (line.startsWith("file ")) {
                String f = line.substring(5).trim();
                a = index.files().get(f.substring(Math.max(f.lastIndexOf('/'), f.lastIndexOf('\\')) + 1));
            }
            if (a != null) {
                Blame fromTrace = blameTrace(block, index, label, "it failed while the game was loading");
                String detail = fromTrace != null && fromTrace.addon() == a ? fromTrace.why()
                        : "it failed while the game was loading: " + shorten(first.replaceFirst("^\\S+\\s*", ""), 140);
                return new Blame(a, ShellText.safe(detail), label);
            }
        }
        return blameTrace(block, index, label, "it failed while the game was loading");
    }

    /**
     * Throwables in printStackTrace form, outermost first. Each: header line and frames (class, method).
     */
    record Thrown(String header, List<String[]> frames) {
    }

    static List<Thrown> parse(String text) {
        List<Thrown> out = new ArrayList<>();
        String header = null;
        List<String[]> frames = new ArrayList<>();
        for (String line : text.lines().toList()) {
            Matcher m = FRAME.matcher(line);
            if (m.find()) {
                if (header == null) {
                    header = "";
                }
                frames.add(new String[]{m.group(1), m.group(2)});
                continue;
            }
            String t = line.strip();
            boolean causedBy = t.startsWith("Caused by: ") || t.startsWith("Suppressed: ");
            boolean looksThrown = causedBy || (!t.isEmpty() && !t.startsWith("...") && t.matches("^[\\w$.]+(Exception|Error|Throwable|Failure)[\\w$]*(: .*)?$"));
            if (looksThrown) {
                if (header != null) {
                    out.add(new Thrown(header, frames));
                }
                header = causedBy ? t.substring(t.indexOf(": ") + 2) : t;
                frames = new ArrayList<>();
            }
        }
        if (header != null) {
            out.add(new Thrown(header, frames));
        }
        return out;
    }

    /** Deepest cause first, topmost addon frame first; then the messages (mixin errors name the mixin and its mod). */
    static Blame blameTrace(String text, Index index, String label, String what) {
        List<Thrown> chain = parse(text);
        for (int i = chain.size() - 1; i >= 0; i--) {
            Thrown t = chain.get(i);
            for (String[] f : t.frames()) {
                Addon a = index.byClass(f[0]);
                if (a == null) {
                    a = index.byMethod(f[1]);
                }
                if (a != null) {
                    String cls = f[0].substring(f[0].lastIndexOf('.') + 1);
                    return new Blame(a, ShellText.safe(what + ": " + summary(chain.get(i).header()) + " in " + cls + "." + f[1]), label);
                }
            }
            Addon a = byMessage(t.header(), index);
            if (a != null) {
                return new Blame(a, ShellText.safe(what + ": " + summary(t.header())), label);
            }
        }
        return null;
    }

    private static Addon byMessage(String message, Index index) {
        Matcher m = FROM_MOD.matcher(message);
        while (m.find()) {
            Addon a = index.modIds().get(m.group(1));
            if (a != null) {
                return a;
            }
        }
        Matcher c = CLASS_TOKEN.matcher(message);
        while (c.find()) {
            String token = c.group();
            Addon a = index.resources().get(token.substring(token.lastIndexOf('/') + 1));
            if (a == null && !token.endsWith(".json")) {
                a = index.byClass(token.replace('/', '.'));
            }
            if (a != null) {
                return a;
            }
        }
        return null;
    }

    /** "java.lang.NullPointerException: Cannot invoke ..." to "NullPointerException: Cannot invoke ...", shortened. */
    static String summary(String header) {
        String h = header.strip();
        int colon = h.indexOf(": ");
        String type = colon > 0 ? h.substring(0, colon) : h;
        String msg = colon > 0 ? h.substring(colon + 2) : "";
        type = type.substring(type.lastIndexOf('.') + 1);
        if (type.isEmpty()) {
            return "an error";
        }
        return shorten(msg.isEmpty() ? type : type + ": " + msg, 160);
    }

    private static String shorten(String s, int max) {
        String one = s.replace('\n', ' ').replace('\r', ' ').strip();
        return one.length() > max ? one.substring(0, max - 3) + "..." : one;
    }

    // ---- files ----

    record Journal(long launchMillis, List<Addon> addons) {
    }

    Journal readJournal() {
        Path f = journalFile();
        if (!Files.isRegularFile(f)) {
            return null;
        }
        try {
            Map<String, Object> t = Toml.parse(Files.readString(f, StandardCharsets.UTF_8));
            long launch = Long.parseLong(String.valueOf(t.get("launch")).trim());
            List<Addon> addons = new ArrayList<>();
            if (t.get("addons") instanceof Map<?, ?> m) {
                for (Map.Entry<?, ?> e : m.entrySet()) {
                    if (e.getValue() instanceof Map<?, ?> a) {
                        List<String> ids = new ArrayList<>();
                        if (a.get("ids") instanceof List<?> l) {
                            l.forEach(o -> ids.add(String.valueOf(o)));
                        }
                        String jar = a.get("jar") instanceof String s ? s : "";
                        addons.add(new Addon(String.valueOf(e.getKey()), String.valueOf(a.get("file")), String.valueOf(a.get("name")),
                                ids, jar.isEmpty() ? null : Path.of(jar)));
                    }
                }
            }
            return new Journal(launch, addons);
        } catch (IOException | RuntimeException | Toml.TomlException e) {
            return new Journal(Instant.now().toEpochMilli(), List.of());
        }
    }

    Map<String, Map<String, String>> readQuarantine() {
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        Path f = quarantineFile();
        if (!Files.isRegularFile(f)) {
            return out;
        }
        try {
            Map<String, Object> t = Toml.parse(Files.readString(f, StandardCharsets.UTF_8));
            if (t.get("addons") instanceof Map<?, ?> m) {
                for (Map.Entry<?, ?> e : m.entrySet()) {
                    if (e.getValue() instanceof Map<?, ?> v) {
                        Map<String, String> entry = new LinkedHashMap<>();
                        v.forEach((k, x) -> entry.put(String.valueOf(k), String.valueOf(x)));
                        out.put(String.valueOf(e.getKey()), entry);
                    }
                }
            }
        } catch (IOException | RuntimeException | Toml.TomlException e) {
            // a damaged file switches nothing off
        }
        return out;
    }

    private void writeQuarantine(Map<String, Map<String, String>> q) {
        TomlWriter w = new TomlWriter()
                .comment("Neo Tinkers' addon bridge crash guard: addons switched off because they crashed the game.")
                .comment("An addon is tried again by itself when it, Neo Tinkers' or NeoForge is updated.")
                .comment("To try one sooner, delete its section, or delete this file to try them all.");
        for (Map.Entry<String, Map<String, String>> e : q.entrySet()) {
            w.blank().table("addons." + TomlWriter.key(e.getKey()));
            e.getValue().forEach(w::kv);
        }
        try {
            BridgeCache.writeAtomic(quarantineFile(), w.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // without the file the addon is simply tried again
        }
    }

    static long now() {
        return Instant.now().toEpochMilli();
    }

    static String when(long millis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()).format(WHEN);
    }
}
