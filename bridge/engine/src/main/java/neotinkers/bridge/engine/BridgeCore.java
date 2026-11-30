package neotinkers.bridge.engine;

import neotinkers.bridge.shell.ShellConfig;
import neotinkers.bridge.translator.AddonChecker;
import neotinkers.bridge.translator.AddonReport;
import neotinkers.bridge.translator.JarTranslator;
import neotinkers.bridge.translator.data.DataTranslator;
import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.jar.ModsToml;
import neotinkers.bridge.translator.legacy.CodeAddonTranslator;
import neotinkers.bridge.translator.legacy.FinalVerifier;
import neotinkers.bridge.translator.legacy.LegacyRules;
import neotinkers.bridge.translator.mapping.SrgTable;
import neotinkers.bridge.translator.meta.MetadataTranslator;
import neotinkers.bridge.translator.meta.TargetVersions;
import neotinkers.bridge.translator.verify.ClassSource;
import neotinkers.bridge.translator.verify.TargetClasspath;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Decides what happens to every claimed jar, translates the data addons into the cache and works out the warnings.
 * Free of FML types so it can be unit tested; {@link Engine} feeds it and hands the results to FML.
 * Data addons are translated as in P2. Addons with code (experimental) go through {@link CodeAddonTranslator} and
 * load when the translation verifies (or always, with code_addons = lenient); they need the legacy runtime mod, which
 * the engine adds when at least one of them loads, and the Minecraft 1.20.1 mappings, downloaded once on first use.
 */
public final class BridgeCore {
    /** Bump whenever translation output changes; part of the cache key. */
    public static final String TRANSLATOR_VERSION = "p3.12";
    /** Untranslated references listed in a skip reason. */
    private static final int REASON_REFS = 3;

    private static final Set<String> PLATFORM = Set.of("forge", "minecraft", "neoforge", "tconstruct", "mantle", "java");

    /**
     * @param claimed    claimed jars in mods folder order
     * @param nativeMods mod id to version of every mod FML already found (Minecraft, NeoForge, Neo Tinkers', ...)
     */
    public record Input(List<Path> claimed, ShellConfig config, Map<String, String> nativeMods, BridgeCache cache,
                        boolean dedicatedServer, String shellVersion, Path legacyRuntime,
                        String legacyRuntimeSha256, MappingSource mappings, List<Path> classpath, List<ClassSource> modSources,
                        Map<String, String> quarantine) {
        public Input {
            quarantine = quarantine == null ? Map.of() : Map.copyOf(quarantine);
        }

        /** Without crash guard entries. */
        public Input(List<Path> claimed, ShellConfig config, Map<String, String> nativeMods, BridgeCache cache,
                     boolean dedicatedServer, String shellVersion, Path legacyRuntime, String legacyRuntimeSha256,
                     MappingSource mappings, List<Path> classpath, List<ClassSource> modSources) {
            this(claimed, config, nativeMods, cache, dedicatedServer, shellVersion, legacyRuntime, legacyRuntimeSha256, mappings,
                    classpath, modSources, Map.of());
        }

        /** Data addons only (no runtime, no mappings): the P2 behaviour. */
        public Input(List<Path> claimed, ShellConfig config, Map<String, String> nativeMods, BridgeCache cache,
                     boolean dedicatedServer, String shellVersion) {
            this(claimed, config, nativeMods, cache, dedicatedServer, shellVersion, null, null, null, List.of(), List.of(), Map.of());
        }
    }

    /** Supplies the SRG to Mojang table; downloading it is slow and may fail, so it is only asked for when needed. */
    @FunctionalInterface
    public interface MappingSource {
        SrgTable get() throws IOException;
    }

    /**
     * Outcome for one claimed jar. {@code translated} is set for loaded addons; {@code key} is the cache key (also the crash
     * guard's key), null when the jar could not be read.
     */
    public record Decision(Path source, String fileName, String sha256, List<String> modIds, String displayName,
                           boolean loaded, String reason, Path translated, boolean cacheHit, Path report,
                           boolean code, String key) {
    }

    /**
     * @param warnings           every warning for this launch
     * @param warningsAsIssues   true: report them as loading warnings (dedicated server always, client when the set
     *                           changed since the last launch); false: only log them
     * @param log                lines for the game log
     */
    public record Outcome(List<Decision> decisions, List<String> warnings, boolean warningsAsIssues, List<String> log,
                          String fingerprint) {
        public List<Decision> loaded() {
            return decisions.stream().filter(Decision::loaded).toList();
        }

        /** True when a loaded addon has code, so the legacy runtime has to be added. */
        public boolean needsRuntime() {
            return decisions.stream().anyMatch(d -> d.loaded() && d.code());
        }
    }

    /** Mutable working record per jar. */
    static final class Work {
        final Path source;
        final String fileName;
        JarModel jar;
        String sha256;
        String key;
        List<String> modIds = List.of();
        String name;
        String reason;
        Path translated;
        boolean cacheHit;
        AddonReport report;
        JarTranslator.TranslatedJar translation;
        boolean code;
        CodeAddonTranslator.Result legacy;

        Work(Path source) {
            this.source = source;
            this.fileName = source.getFileName().toString();
            this.name = fileName;
        }
    }

    public Outcome run(Input in) throws IOException {
        List<String> log = new ArrayList<>();
        String fingerprint = fingerprint(in.nativeMods(), in.shellVersion());
        List<Work> works = new ArrayList<>();
        Map<String, Work> legacyIds = new LinkedHashMap<>();
        List<Path> sources = new ArrayList<>(in.claimed());
        for (int index = 0; index < sources.size(); index++) {
            Path p = sources.get(index);
            Work w = new Work(p);
            works.add(w);
            try {
                w.jar = JarModel.read(p);
                w.sha256 = w.jar.sha256();
                w.code = hasCode(w.jar);
                w.key = cacheKey(w, in, fingerprint);
                w.modIds = w.jar.modIds();
                ModsToml toml = w.jar.modsToml();
                if (toml != null && !toml.mods().isEmpty() && toml.mods().get(0).displayName() != null) {
                    w.name = toml.mods().get(0).displayName();
                }
                w.reason = firstProblem(w, in, legacyIds);
                if (w.reason == null) {
                    for (String id : w.modIds) {
                        legacyIds.put(id, w);
                    }
                    sources.addAll(nestedLegacyAddons(w, in, log));
                }
            } catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
                // one unreadable jar only switches itself off, never the other addons
                w.jar = null;
                w.reason = "it could not be read (" + describe(e) + ")";
            }
        }
        Map<String, Work> allLegacy = new LinkedHashMap<>();
        for (Work w : works) {
            for (String id : w.modIds) {
                allLegacy.putIfAbsent(id, w);
            }
        }
        resolveDependencies(works, in.nativeMods(), allLegacy);
        legacyIds.clear();
        for (Work w : works) {
            if (w.reason == null) {
                w.modIds.forEach(id -> legacyIds.putIfAbsent(id, w));
            }
        }

        TargetVersions versions = TargetVersions.of(in.nativeMods().get("tconstruct"), in.nativeMods().get("mantle"));
        boolean anyCode = works.stream().anyMatch(w -> w.reason == null && w.code);
        // code is verified against the real game: the JDK, every library and mod jar, and the legacy runtime
        TargetClasspath.Builder tb = TargetClasspath.builder().includeJdk(anyCode);
        in.nativeMods().forEach((id, v) -> tb.addMod(id, v, "loaded"));
        if (anyCode) {
            for (ClassSource source : in.modSources()) {
                tb.addSource(source, roleOf(source));
            }
            for (Path jar : in.classpath()) {
                try {
                    tb.addJar(jar);
                } catch (RuntimeException e) {
                    log.add("could not index " + jar + " for verification: " + e);
                }
            }
            if (in.legacyRuntime() != null) {
                tb.addJar(in.legacyRuntime());
            }
        }
        legacyIds.forEach((id, w) -> tb.addMod(id, "legacy", w.fileName));
        try (TargetClasspath target = tb.build()) {
            AddonChecker checker = new AddonChecker(SrgTable.empty(), target, versions);
            Set<String> addonIds = new LinkedHashSet<>(legacyIds.keySet());
            // translated legacy addons other addons build on (Tinkers' Advanced Materials on Tinkers' Advanced): their
            // classes join the classpath of later addons, which are translated after the addons they depend on
            List<TargetClasspath.Entry> legacyClasses = new ArrayList<>();
            for (Work w : dependencyOrder(works, legacyIds)) {
                if (w.jar != null) {
                    try {
                        w.report = checker.check(w.jar, addonIds);
                    } catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
                        log.add("check of " + w.fileName + " failed: " + e);
                    }
                }
                if (w.reason != null) {
                    continue;
                }
                Path out = in.cache().translatedJar(w.fileName, w.key);
                try {
                    if (BridgeCache.usable(out)) {
                        w.cacheHit = true;
                    } else if (w.code) {
                        boolean ok;
                        if (legacyClasses.isEmpty()) {
                            ok = translateCode(w, in, target, versions, log);
                        } else {
                            try (TargetClasspath withLegacy = target.extend(List.copyOf(legacyClasses))) {
                                ok = translateCode(w, in, withLegacy, versions, log);
                            }
                        }
                        if (!ok) {
                            continue;
                        }
                        BridgeCache.writeAtomic(out, w.translation.toZip());
                    } else {
                        w.translation = checker.translate(w.jar, new JarTranslator.Options(
                                new MetadataTranslator.Options(Messages.descriptionNote(w.fileName), true), true));
                        BridgeCache.writeAtomic(out, w.translation.toZip());
                    }
                    w.translated = out;
                    if (w.code) {
                        legacyClasses.add(new TargetClasspath.Entry(ClassSource.jar(out), TargetClasspath.Role.MOD));
                    }
                } catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
                    // a translator failure on one addon (a class ASM cannot handle, a cycle in its hierarchy) leaves the others alone
                    w.reason = "it could not be translated (" + describe(e) + ")";
                    log.add("translation of " + w.fileName + " failed: " + e);
                }
            }
            for (TargetClasspath.Entry e : legacyClasses) {
                try {
                    e.source().close();
                } catch (IOException ex) {
                    log.add("could not close " + e.source().label() + ": " + ex);
                }
            }
        }

        List<Decision> decisions = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        List<String> running = new ArrayList<>();
        Map<String, String> loadedNow = new TreeMap<>();
        for (Work w : works) {
            Path report = in.cache().reportFile(w.fileName);
            writeReport(report, w, fingerprint);
            String reportShown = in.cache().dir().getParent().getParent().relativize(report).toString().replace('\\', '/');
            boolean loaded = w.reason == null;
            decisions.add(new Decision(w.source, w.fileName, w.sha256, w.modIds, w.name, loaded, w.reason,
                    w.translated, w.cacheHit, report, w.code, w.key));
            if (loaded) {
                for (String id : w.modIds) {
                    loadedNow.put(id, w.name);
                }
                log.add("loaded " + w.fileName + " as " + String.join(", ", w.modIds)
                        + (w.cacheHit ? ", reused cached translation " : ", translated to ") + w.translated.getFileName());
                running.add(w.name);
            } else {
                log.add("skipped " + w.fileName + ": " + w.reason);
                warnings.add(Messages.skipped(w.name, w.fileName, w.reason, reportShown));
            }
        }
        if (!running.isEmpty()) {
            // one general warning for everything that runs, before the warnings about addons that cannot
            warnings.add(0, Messages.running(running));
        }
        // the signature leaves out the one time "was loaded last time" notes: otherwise their disappearing on the launch after
        // would count as a change and put the same warning screen up a second time
        String signature = BridgeCache.signature(warnings);
        BridgeCache.State last = in.cache().readState();
        boolean nowOff = false;
        for (Map.Entry<String, String> e : last.loaded().entrySet()) {
            if (!loadedNow.containsKey(e.getKey()) && !in.nativeMods().containsKey(e.getKey())) {
                warnings.add(Messages.nowOff(e.getValue(), e.getKey()));
                nowOff = true;
            }
        }
        boolean asIssues = !warnings.isEmpty() && (in.dedicatedServer() || nowOff || !signature.equals(last.warningSignature()));
        if (!warnings.isEmpty() && !asIssues) {
            log.add("the set of bridge warnings is unchanged since the last launch, so the client warning screen is not shown again");
        }
        try {
            in.cache().writeState(new BridgeCache.State(loadedNow, signature));
        } catch (IOException | RuntimeException e) {
            // a read only cache folder costs the "now off" warnings next time, never this launch
            log.add("could not write the bridge state: " + e);
        }
        return new Outcome(decisions, warnings, asIssues, log, fingerprint);
    }

    /** The cache key of a read jar: source hash, target versions and everything that changes its translation. */
    static String cacheKey(Work w, Input in, String fingerprint) {
        String version = w.code ? TRANSLATOR_VERSION + ";code=" + in.config().codeAddons() + ";runtime=" + in.legacyRuntimeSha256()
                : TRANSLATOR_VERSION;
        return BridgeCache.key(w.sha256, fingerprint, version);
    }

    /** "IllegalStateException: message" for a skip reason, shortened. */
    static String describe(Throwable t) {
        String m = t.getMessage();
        String s = t.getClass().getSimpleName() + (m == null || m.isBlank() ? "" : ": " + m);
        return s.length() > 200 ? s.substring(0, 197) + "..." : s;
    }

    private SrgTable table;
    private String tableProblem;
    private LegacyRules rules;

    /**
     * Translates an addon with code and applies the code_addons policy. Returns false (with {@code w.reason} set) when
     * the addon does not load.
     */
    private boolean translateCode(Work w, Input in, TargetClasspath target, TargetVersions versions, List<String> log) {
        if (table == null && tableProblem == null) {
            try {
                table = in.mappings().get();
            } catch (IOException | RuntimeException e) {
                tableProblem = e.getMessage();
                log.add("the Minecraft 1.20.1 mappings are not available: " + e);
            }
        }
        if (table == null) {
            w.reason = "the Minecraft 1.20.1 mappings it needs could not be downloaded (" + tableProblem
                    + "); they are fetched once from Mojang, so start the game with internet access one time";
            return false;
        }
        if (rules == null) {
            rules = LegacyRules.bundled();
        }
        w.legacy = new CodeAddonTranslator(table, rules).translate(w.jar, target, versions, Messages.descriptionNote(w.fileName));
        w.translation = w.legacy.jar();
        List<FinalVerifier.Issue> issues = w.legacy.runtimeIssues();
        Set<String> neededMods = new java.util.TreeSet<>();
        for (FinalVerifier.Issue i : issues) {
            if (i.kind() == FinalVerifier.Kind.NEEDS_MOD) {
                String[] parts = i.ref().split("/");
                neededMods.add(parts.length > 1 ? parts[parts.length > 2 ? 1 : 0] : i.ref());
            }
        }
        if (!neededMods.isEmpty()) {
            // a hard dependency the addon never declared: no setting can make it load
            w.reason = Messages.needs(neededMods) + " (some of its blocks or items build on classes from there)";
            return false;
        }
        if (!issues.isEmpty() && !ShellConfig.CODE_LENIENT.equals(in.config().codeAddons())) {
            StringBuilder sb = new StringBuilder();
            sb.append(issues.size()).append(issues.size() == 1 ? " reference" : " references")
                    .append(" in it could not be translated to NeoForge 1.21.1 (");
            for (int i = 0; i < Math.min(REASON_REFS, issues.size()); i++) {
                sb.append(i == 0 ? "" : ", ").append(readable(issues.get(i).ref()));
            }
            sb.append(issues.size() > REASON_REFS ? ", ...)" : ")");
            w.reason = sb.toString();
            return false;
        }
        return true;
    }

    private static TargetClasspath.Role roleOf(ClassSource source) {
        if (source.contains("net/minecraft/world/item/Item")) {
            return TargetClasspath.Role.MINECRAFT;
        } else if (source.contains("slimeknights/tconstruct/TConstruct")) {
            return TargetClasspath.Role.TINKERS;
        } else if (source.contains("slimeknights/mantle/Mantle")) {
            return TargetClasspath.Role.MANTLE;
        }
        return TargetClasspath.Role.MOD;
    }

    /** {@code pkg/Owner.name(desc)} to {@code Owner.name}, short enough for a warning screen. */
    static String readable(String ref) {
        String r = ref;
        int paren = r.indexOf('(');
        int colon = r.indexOf(':');
        int cut = paren >= 0 ? paren : colon >= 0 ? colon : r.length();
        r = r.substring(0, cut);
        int dot = r.lastIndexOf('.');
        String owner = dot >= 0 ? r.substring(0, dot) : r;
        String member = dot >= 0 ? r.substring(dot) : "";
        return owner.substring(owner.lastIndexOf('/') + 1).replace('$', '.') + member;
    }

    /**
     * Addons that only work on the client and crash a dedicated server the same way on Forge (they build client classes in
     * their mod constructor). Players install them on the client only; a server that has them skips them.
     */
    static final Set<String> CLIENT_ONLY = Set.of(
            "tponder"); // Tinkers' Ponder: Ponder's scene index is client code

    /** Works with every addon after the legacy addons it declares a dependency on (others keep their order). */
    private static List<Work> dependencyOrder(List<Work> works, Map<String, Work> legacyIds) {
        List<Work> out = new ArrayList<>();
        Set<Work> done = new java.util.HashSet<>();
        Set<Work> visiting = new java.util.HashSet<>();
        for (Work w : works) {
            visit(w, legacyIds, out, done, visiting);
        }
        return out;
    }

    private static void visit(Work w, Map<String, Work> legacyIds, List<Work> out, Set<Work> done, Set<Work> visiting) {
        if (done.contains(w) || !visiting.add(w)) {
            return;
        }
        if (w.jar != null && w.jar.modsToml() != null) {
            for (neotinkers.bridge.translator.jar.ModsToml.Dependency d : w.jar.modsToml().dependencies()) {
                Work dep = d.modId() == null ? null : legacyIds.get(d.modId());
                if (dep != null && dep != w) {
                    visit(dep, legacyIds, out, done, visiting);
                }
            }
        }
        visiting.remove(w);
        done.add(w);
        out.add(w);
    }

    /**
     * Legacy Tinkers addons nested in a claimed addon (jar-in-jar), extracted to the cache to be translated like any
     * claimed jar: on Forge they load from inside the addon (Tinkers' Useful Items bundles Qikas TconLib). Nested mods
     * a NeoForge version is installed for are left out (the NeoForge one is used, as jar-in-jar would pick one).
     */
    private static List<Path> nestedLegacyAddons(Work outer, Input in, List<String> log) {
        List<Path> out = new ArrayList<>();
        for (JarModel.NestedJar nested : outer.jar.nestedJars()) {
            if (!nested.isForgeMod()) {
                continue;
            }
            byte[] toml = nested.model().entries().get("META-INF/mods.toml");
            if (toml == null || !neotinkers.bridge.shell.ClaimScanner.isLegacyTinkersAddon(new String(toml, StandardCharsets.UTF_8))) {
                continue;
            }
            String name = nested.path().substring(nested.path().lastIndexOf('/') + 1);
            String installed = nested.model().modIds().stream().filter(in.nativeMods()::containsKey).findFirst().orElse(null);
            if (installed != null) {
                log.add(name + " (nested in " + outer.fileName + "): the installed NeoForge " + installed + " is used");
                continue;
            }
            byte[] bytes = outer.jar.entries().get(nested.path());
            if (bytes == null) {
                continue;
            }
            try {
                Path dir = in.cache().dir().resolve("nested").resolve(neotinkers.bridge.translator.util.Hashing.sha256(bytes).substring(0, 16));
                Path file = dir.resolve(name);
                if (!java.nio.file.Files.isRegularFile(file)) {
                    java.nio.file.Files.createDirectories(dir);
                    Path tmp = java.nio.file.Files.createTempFile(dir, name, ".tmp");
                    java.nio.file.Files.write(tmp, bytes);
                    java.nio.file.Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                }
                log.add(name + " (nested in " + outer.fileName + ") is translated as a legacy addon of its own");
                out.add(file);
            } catch (IOException | RuntimeException e) {
                log.add(name + " (nested in " + outer.fileName + ") could not be extracted: " + e);
            }
        }
        return out;
    }

    /** First reason a jar cannot be loaded, before dependencies are considered; null when it may load. */
    private static String firstProblem(Work w, Input in, Map<String, Work> legacyIds) {
        if (in.config().isDisabled(w.fileName, w.modIds)) {
            return "it is switched off in config/" + ShellConfig.FILE_NAME;
        }
        String crashed = w.key == null ? null : in.quarantine().get(w.key);
        if (crashed != null) {
            return crashed;
        }
        if (hasCode(w.jar)) {
            if (ShellConfig.CODE_OFF.equals(in.config().codeAddons())) {
                return "it contains code, and config/" + ShellConfig.FILE_NAME + " has code_addons = \"off\"";
            }
            if (in.legacyRuntime() == null || in.mappings() == null) {
                return Messages.CONTAINS_CODE;
            }
        }
        if (w.jar.modsToml() == null) {
            return "its META-INF/mods.toml could not be read (" + w.jar.modsTomlError() + ")";
        }
        if (w.modIds.isEmpty()) {
            return "its META-INF/mods.toml declares no mod";
        }
        String notSupported = Messages.notSupported(w.modIds);
        if (notSupported != null) {
            return notSupported;
        }
        if (in.dedicatedServer() && w.modIds.stream().anyMatch(CLIENT_ONLY::contains)) {
            return "it only runs on the client (servers do not need it)";
        }
        for (String id : w.modIds) {
            if (in.nativeMods().containsKey(id)) {
                return "a NeoForge version of " + id + " is already installed";
            }
            Work other = legacyIds.get(id);
            if (other != null) {
                return "another legacy jar already provides " + id + " (" + other.fileName + ")";
            }
        }
        return null;
    }

    /** Any class file, in the jar itself or in a jar-in-jar entry. */
    static boolean hasCode(JarModel jar) {
        if (jar.classCountRaw() > 0) {
            return true;
        }
        for (JarModel.NestedJar n : jar.nestedJars()) {
            if (n.model() == null || hasCode(n.model())) {
                return true;
            }
        }
        return false;
    }

    /** Required mods must be loaded natively or by another addon that loads; repeats until stable. */
    private static void resolveDependencies(List<Work> works, Map<String, String> nativeMods, Map<String, Work> allLegacy) {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Work w : works) {
                if (w.reason != null || w.jar == null || w.jar.modsToml() == null) {
                    continue;
                }
                List<String> missing = new ArrayList<>();
                List<String> off = new ArrayList<>();
                for (ModsToml.Dependency d : w.jar.modsToml().dependencies()) {
                    String id = d.modId();
                    String gap = id == null || !d.required() ? null : Messages.versionGap(id, d.versionRange(), nativeMods.get(id));
                    if (gap != null) {
                        w.reason = gap;
                        break;
                    }
                    if (id == null || !d.required() || PLATFORM.contains(id) || w.modIds.contains(id) || nativeMods.containsKey(id)
                            || nativeMods.containsKey(neotinkers.bridge.translator.meta.ModIdRenames.map(id))) {
                        continue;
                    }
                    Work provider = allLegacy.get(id);
                    if (provider == null) {
                        if (!missing.contains(id)) {
                            missing.add(id);
                        }
                    } else if (provider.reason != null) {
                        off.add(provider.name + " (" + id + ")");
                    }
                }
                if (w.reason != null) {
                    changed = true;
                    continue;
                }
                if (!off.isEmpty()) {
                    w.reason = "it depends on " + String.join(", ", off) + ", which " + (off.size() == 1 ? "was" : "were") + " not loaded";
                } else if (!missing.isEmpty()) {
                    w.reason = Messages.needs(missing);
                }
                if (w.reason != null) {
                    changed = true;
                }
            }
        }
    }

    /** Versions the translation depends on. */
    public static String fingerprint(Map<String, String> nativeMods, String shellVersion) {
        return "minecraft=" + nativeMods.get("minecraft") + ";neoforge=" + nativeMods.get("neoforge")
                + ";tconstruct=" + nativeMods.get("tconstruct") + ";mantle=" + nativeMods.get("mantle") + ";shell=" + shellVersion;
    }

    private static void writeReport(Path file, Work w, String fingerprint) {
        StringBuilder sb = new StringBuilder();
        sb.append("Neo Tinkers' addon bridge report\n\n");
        sb.append("jar: ").append(w.fileName).append('\n');
        sb.append("sha256: ").append(w.sha256).append('\n');
        sb.append("mods: ").append(String.join(", ", w.modIds)).append(" (").append(w.name).append(")\n");
        sb.append("result: ").append(w.reason == null ? "loaded" : "not loaded, " + w.reason).append('\n');
        sb.append("target: ").append(fingerprint).append(", translator ").append(TRANSLATOR_VERSION).append('\n');
        if (w.translated != null) {
            sb.append("translated jar: ").append(w.translated.getFileName()).append(w.cacheHit ? " (reused from cache)" : "").append('\n');
        }
        if (w.report != null) {
            sb.append("\nchecker: tier ").append(w.report.tier()).append(", verdict ").append(w.report.verdict()).append('\n');
            for (String r : w.report.verdictReasons()) {
                sb.append("  ").append(r).append('\n');
            }
            DataTranslator.Stats s = w.report.data().stats();
            sb.append("data: ").append(s.dataFiles()).append(" data and ").append(s.assetFiles()).append(" asset files, ")
                    .append(s.pathRenamed()).append(" moved, ").append(s.jsonRewritten()).append(" rewritten, ")
                    .append(s.untranslatableFiles()).append(" untranslatable\n");
        }
        if (w.legacy != null) {
            CodeAddonTranslator.Result l = w.legacy;
            sb.append("\ncode translation: ").append(l.counts()).append('\n');
            sb.append("untranslated references in game code: ").append(l.runtimeIssues().size())
                    .append(", in data generators only: ").append(l.datagenIssues()).append('\n');
            if (!l.optionalMods().isEmpty()) {
                sb.append("integrations with mods that are not installed (only run when they are): ").append(l.optionalMods()).append('\n');
            }
            for (FinalVerifier.Issue i : l.runtimeIssues()) {
                sb.append("  ").append(i).append('\n');
            }
            for (String pr : l.problems()) {
                sb.append("  rewrite: ").append(pr).append('\n');
            }
            for (String n : l.droppedNested()) {
                sb.append("  bundled Forge library left out: ").append(n).append('\n');
            }
        }
        if (w.translation != null) {
            if (!w.translation.dropped().isEmpty()) {
                sb.append("\ndropped data files (could not be translated):\n");
                for (String d : w.translation.dropped()) {
                    sb.append("  ").append(d).append('\n');
                }
            }
            for (DataTranslator.Issue i : w.translation.data().issues()) {
                if (i.severity() == DataTranslator.Severity.WARNING) {
                    sb.append("warning: ").append(i.path()).append(": ").append(i.message()).append('\n');
                }
            }
            for (String n : w.translation.notes()) {
                sb.append("metadata: ").append(n).append('\n');
            }
        } else if (w.report != null && w.reason == null && w.cacheHit) {
            sb.append("\ndropped data files (could not be translated): ").append(w.report.data().untranslatable().size()).append('\n');
            for (DataTranslator.Issue i : w.report.data().untranslatable()) {
                sb.append("  ").append(i.path()).append(": ").append(i.message()).append('\n');
            }
        }
        try {
            BridgeCache.writeAtomic(file, sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            // a missing report never stops loading
        }
    }
}
