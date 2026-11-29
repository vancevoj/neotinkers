package neotinkers.bridge.check;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import neotinkers.bridge.translator.AddonChecker;
import neotinkers.bridge.translator.AddonReport;
import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.mapping.Downloader;
import neotinkers.bridge.translator.mapping.MappingProvider;
import neotinkers.bridge.translator.mapping.SrgTable;
import neotinkers.bridge.translator.meta.TargetVersions;
import neotinkers.bridge.translator.verify.TargetClasspath;

import java.io.IOException;
import java.io.PrintStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * {@code java -jar check.jar [options] addon.jar|dir ...}
 * <p>
 * Prints a readable per-addon compatibility report and optionally writes JSON. Exit code is 0 whatever the
 * addons' verdicts are; 2 means the tool itself could not run (bad arguments, no target, mappings unavailable).
 */
public final class CheckMain {
    private static final String USAGE = """
            usage: java -jar check.jar [options] <addon.jar | dir>...
              --target-dir DIR       1.21.1 target classpath: every *.jar below DIR (repeatable)
              --target JAR           add one target jar (repeatable)
              --cache DIR            mapping cache (default ./build/neotinkers-bridge-cache)
              --mappings-seed DIR    use already downloaded client.txt, server.txt and the MCPConfig zip
              --offline              never download (needs a filled cache or seed)
              --json FILE            write the full report as JSON
              --report FILE          also write the text report to FILE
              --max-refs N           unresolved references shown per addon (default 12)
              --tconstruct-version V installed Neo Tinkers' version (default: read from the target)
              --mantle-version V     installed Neo Mantle version (default: read from the target)
              --quiet                only the summary table
            """;

    private CheckMain() {
    }

    public static void main(String[] args) {
        int code;
        try {
            code = run(args, System.out);
        } catch (UsageException e) {
            System.err.println(e.getMessage());
            System.err.print(USAGE);
            code = 2;
        } catch (Exception e) {
            System.err.println("check failed: " + e);
            e.printStackTrace(System.err);
            code = 2;
        }
        System.exit(code);
    }

    static final class UsageException extends Exception {
        UsageException(String m) {
            super(m);
        }
    }

    static int run(String[] args, PrintStream console) throws Exception {
        List<Path> targetDirs = new ArrayList<>();
        List<Path> targetJars = new ArrayList<>();
        List<Path> inputs = new ArrayList<>();
        Path cache = Path.of("build", "neotinkers-bridge-cache");
        Path seed = null;
        Path json = null;
        Path reportFile = null;
        boolean offline = false;
        boolean quiet = false;
        int maxRefs = 12;
        String tcVersion = null;
        String mantleVersion = null;
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            switch (a) {
                case "--target-dir" -> targetDirs.add(Path.of(need(args, ++i, a)));
                case "--target" -> targetJars.add(Path.of(need(args, ++i, a)));
                case "--cache" -> cache = Path.of(need(args, ++i, a));
                case "--mappings-seed" -> seed = Path.of(need(args, ++i, a));
                case "--json" -> json = Path.of(need(args, ++i, a));
                case "--report" -> reportFile = Path.of(need(args, ++i, a));
                case "--max-refs" -> maxRefs = Integer.parseInt(need(args, ++i, a));
                case "--tconstruct-version" -> tcVersion = need(args, ++i, a);
                case "--mantle-version" -> mantleVersion = need(args, ++i, a);
                case "--offline" -> offline = true;
                case "--quiet" -> quiet = true;
                case "-h", "--help" -> throw new UsageException("Neo Tinkers' Addon Bridge checker");
                default -> {
                    if (a.startsWith("--")) {
                        throw new UsageException("unknown option " + a);
                    }
                    inputs.add(Path.of(a));
                }
            }
        }
        if (inputs.isEmpty()) {
            throw new UsageException("no addon jars given");
        }
        if (targetDirs.isEmpty() && targetJars.isEmpty()) {
            throw new UsageException("no target classpath (--target-dir or --target)");
        }
        List<Path> jars = new ArrayList<>();
        for (Path p : inputs) {
            if (Files.isDirectory(p)) {
                try (Stream<Path> s = Files.walk(p)) {
                    s.filter(x -> x.getFileName().toString().endsWith(".jar") && Files.isRegularFile(x)).sorted().forEach(jars::add);
                }
            } else {
                jars.add(p);
            }
        }

        MappingProvider mappings = new MappingProvider(cache, offline ? Downloader.offline() : Downloader.http(), seed);
        SrgTable table = mappings.get();
        TargetClasspath.Builder tb = TargetClasspath.builder();
        for (Path d : targetDirs) {
            tb.addDirectory(d);
        }
        for (Path j : targetJars) {
            tb.addJar(j);
        }
        StringBuilder text = new StringBuilder();
        List<AddonReport> reports = new ArrayList<>();
        List<String[]> failures = new ArrayList<>();
        try (TargetClasspath target = tb.build()) {
            String tc = tcVersion != null ? tcVersion : target.modVersion("tconstruct").orElse(null);
            String mantle = mantleVersion != null ? mantleVersion : target.modVersion("mantle").orElse(null);
            TargetVersions versions = TargetVersions.of(tc, mantle);
            TextReport.header(text, table, mappings.events(), target, versions, jars.size());
            AddonChecker checker = new AddonChecker(table, target, versions);
            List<JarModel> models = new ArrayList<>();
            for (Path p : jars) {
                try {
                    models.add(JarModel.read(p));
                } catch (IOException | RuntimeException e) {
                    failures.add(new String[]{p.toString(), "unreadable: " + e});
                }
            }
            reports.addAll(checkAll(checker, models, failures));
            if (!quiet) {
                for (AddonReport r : reports) {
                    TextReport.addon(text, r, maxRefs);
                }
            }
            TextReport.summary(text, reports, failures);
            if (json != null) {
                writeJson(json, table, mappings.events(), target, versions, reports, failures);
            }
        }
        console.print(text);
        if (reportFile != null) {
            Files.createDirectories(reportFile.toAbsolutePath().getParent());
            Files.writeString(reportFile, text, StandardCharsets.UTF_8);
        }
        return 0;
    }

    /** Batch check, falling back to one by one so a single bad jar never hides the others. */
    private static List<AddonReport> checkAll(AddonChecker checker, List<JarModel> models, List<String[]> failures) {
        try {
            return checker.checkAll(models);
        } catch (RuntimeException batchFailure) {
            List<AddonReport> out = new ArrayList<>();
            for (JarModel m : models) {
                try {
                    out.add(checker.checkAll(List.of(m)).get(0));
                } catch (RuntimeException e) {
                    failures.add(new String[]{m.fileName(), "check failed: " + e});
                }
            }
            return out;
        }
    }

    private static String need(String[] args, int i, String opt) throws UsageException {
        if (i >= args.length) {
            throw new UsageException(opt + " needs a value");
        }
        return args[i];
    }

    private static void writeJson(Path out, SrgTable table, List<String> events, TargetClasspath target, TargetVersions versions,
                                  List<AddonReport> reports, List<String[]> failures) throws IOException {
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        JsonObject root = new JsonObject();
        root.addProperty("tool", "neotinkers-bridge check 0.1.0-p1");
        root.addProperty("generated", Instant.now().toString());
        root.add("mappings", gson.toJsonTree(table.stats()));
        root.add("mappingEvents", gson.toJsonTree(events));
        JsonObject t = new JsonObject();
        JsonArray entries = new JsonArray();
        for (TargetClasspath.Entry e : target.entries()) {
            JsonObject o = new JsonObject();
            o.addProperty("source", e.source().label());
            o.addProperty("role", e.role().name());
            entries.add(o);
        }
        t.add("entries", entries);
        t.add("mods", gson.toJsonTree(target.mods()));
        t.add("versions", gson.toJsonTree(versions));
        root.add("target", t);
        root.add("addons", gson.toJsonTree(reports));
        JsonArray fail = new JsonArray();
        for (String[] f : failures) {
            JsonObject o = new JsonObject();
            o.addProperty("file", f[0]);
            o.addProperty("error", f[1]);
            fail.add(o);
        }
        root.add("failures", fail);
        Files.createDirectories(out.toAbsolutePath().getParent());
        try (Writer w = Files.newBufferedWriter(out, StandardCharsets.UTF_8)) {
            gson.toJson(root, w);
        }
    }
}
