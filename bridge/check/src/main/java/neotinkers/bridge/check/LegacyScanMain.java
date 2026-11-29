package neotinkers.bridge.check;

import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.legacy.FinalVerifier;
import neotinkers.bridge.translator.legacy.LegacyRules;
import neotinkers.bridge.translator.legacy.LegacyTranslator;
import neotinkers.bridge.translator.mapping.Downloader;
import neotinkers.bridge.translator.mapping.MappingProvider;
import neotinkers.bridge.translator.mapping.SrgTable;
import neotinkers.bridge.translator.remap.AddonRemapper;
import neotinkers.bridge.translator.remap.RemappedClass;
import neotinkers.bridge.translator.verify.TargetClasspath;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Developer tool for the code addon work: runs SRG remap, legacy rewrite and the final verifier over addon jars and
 * prints what is still unresolved, per addon and as one ranked list across all of them.
 * <pre>
 * java -cp check.jar neotinkers.bridge.check.LegacyScanMain --target-dir DIR --mappings-seed DIR [--rules FILE]
 *      [--out FILE] [--show N] addon.jar...
 * </pre>
 */
public final class LegacyScanMain {
    private LegacyScanMain() {
    }

    public static void main(String[] args) throws IOException {
        List<Path> targetDirs = new ArrayList<>();
        List<Path> targetJars = new ArrayList<>();
        List<Path> addons = new ArrayList<>();
        Path seed = null, cache = Path.of("build/neotinkers-bridge-cache"), out = null, rulesFile = null, dump = null;
        int show = 25;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--target-dir" -> targetDirs.add(Path.of(args[++i]));
                case "--target" -> targetJars.add(Path.of(args[++i]));
                case "--mappings-seed" -> seed = Path.of(args[++i]);
                case "--cache" -> cache = Path.of(args[++i]);
                case "--rules" -> rulesFile = Path.of(args[++i]);
                case "--out" -> out = Path.of(args[++i]);
                case "--show" -> show = Integer.parseInt(args[++i]);
                // --dump DIR: also write each translated jar there, to inspect what the bridge made
                case "--dump" -> dump = Path.of(args[++i]);
                default -> addons.add(Path.of(args[i]));
            }
        }
        LegacyRules rules = rulesFile == null ? LegacyRules.bundled() : LegacyRules.parse(Files.newInputStream(rulesFile));
        PrintStream o = out == null ? System.out : new PrintStream(Files.newOutputStream(out), true, StandardCharsets.UTF_8);
        if (!rules.errors().isEmpty()) {
            o.println("RULE ERRORS:");
            rules.errors().forEach(e -> o.println("  " + e));
        }
        o.println("rules: " + rules.size());
        SrgTable table = new MappingProvider(cache, Downloader.offline(), seed).get();
        TargetClasspath.Builder tb = TargetClasspath.builder().includeJdk(true);
        for (Path d : targetDirs) {
            tb.addDirectory(d);
        }
        for (Path j : targetJars) {
            tb.addJar(j);
        }
        Map<String, Integer> all = new HashMap<>();
        Map<String, Set<String>> users = new HashMap<>();
        try (TargetClasspath target = tb.build()) {
            // the exact pipeline the engine runs in game (rewrite, data generation stubs, verification, mixins)
            neotinkers.bridge.translator.legacy.CodeAddonTranslator translator = new neotinkers.bridge.translator.legacy.CodeAddonTranslator(table, rules);
            neotinkers.bridge.translator.meta.TargetVersions versions = neotinkers.bridge.translator.meta.TargetVersions.of("*", "*");
            for (Path p : addons) {
                String name = p.getFileName().toString();
                JarModel jar;
                try {
                    jar = JarModel.read(p);
                } catch (IOException | RuntimeException e) {
                    o.println("== " + name + ": unreadable " + e);
                    continue;
                }
                neotinkers.bridge.translator.legacy.CodeAddonTranslator.Result res = translator.translate(jar, target, versions, "scan");
                if (dump != null) {
                    Files.createDirectories(dump);
                    Files.write(dump.resolve(name), res.jar().toZip());
                }
                List<FinalVerifier.Issue> issues = res.runtimeIssues();
                int dg = res.datagenIssues();
                int opt = res.optionalMods().size();
                Set<String> optionalMods = res.optionalMods();
                int classCount = 0;
                for (String e : res.jar().entries().keySet()) {
                    if (e.endsWith(".class")) {
                        classCount++;
                    }
                }
                final int classes = classCount;
                record R(Map<String, Integer> counts, List<String> problems) {
                }
                R r = new R(res.counts(), res.problems());
                o.println("== " + name + ": " + classes + " classes, "
                        + issues.size() + " runtime issues (+" + dg + " datagen, +" + opt + " optional mod " + optionalMods + "), changes " + r.counts());
                for (String pr : r.problems()) {
                    o.println("   problem: " + pr);
                }
                int n = 0;
                for (FinalVerifier.Issue i : issues) {
                    if (n++ < show) {
                        o.println("   " + i);
                    }
                    String key = i.kind() + " " + i.ref();
                    all.merge(key, 1, Integer::sum);
                    users.computeIfAbsent(key, k -> new HashSet<>()).add(name);
                }
                if (issues.size() > show) {
                    o.println("   ... " + (issues.size() - show) + " more");
                }
            }
        }
        o.println();
        o.println("== ranked across addons (addons using, symbol)");
        Map<String, Integer> byAddons = new LinkedHashMap<>();
        users.entrySet().stream().sorted((a, b) -> b.getValue().size() - a.getValue().size() != 0
                        ? b.getValue().size() - a.getValue().size() : a.getKey().compareTo(b.getKey()))
                .forEach(e -> byAddons.put(e.getKey(), e.getValue().size()));
        byAddons.forEach((k, v) -> o.println(v + "  " + k));
        o.flush();
    }

    private static String mapDesc(LegacyRules rules, String desc) {
        return rules.mapDesc(desc);
    }
}
