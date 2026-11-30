package neotinkers.bridge.engine;

import cpw.mods.jarhandling.JarContents;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.ModLoadingIssue;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.locating.IModFile;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;
import neotinkers.bridge.shell.BridgeEngine;
import neotinkers.bridge.shell.EngineContext;
import neotinkers.bridge.translator.mapping.Downloader;
import neotinkers.bridge.translator.mapping.MappingProvider;
import neotinkers.bridge.translator.util.Hashing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The engine entry point the shell loads through its private class loader. Collects what FML has found, lets
 * {@link BridgeCore} decide and translate, adds the translated jars as normal mod files and reports the warnings.
 */
public final class Engine implements BridgeEngine {
    private static final Logger LOG = LoggerFactory.getLogger("NeoTinkersBridge");
    /** Libraries the engine expects from the service and boot layers; logged so a missing one is easy to spot. */
    private static final List<String> PLATFORM_CLASSES = List.of("com.google.gson.Gson", "org.objectweb.asm.ClassReader",
            "org.objectweb.asm.tree.ClassNode", "org.objectweb.asm.commons.ClassRemapper", "org.slf4j.Logger");

    @Override
    public void run(EngineContext ctx) throws Exception {
        long start = System.nanoTime();
        long launch = CrashGuard.now();
        logPlatform();
        Map<String, String> nativeMods = new LinkedHashMap<>();
        for (IModFile f : ctx.loadedMods()) {
            for (IModInfo m : f.getModInfos()) {
                nativeMods.putIfAbsent(m.getModId(), String.valueOf(m.getVersion()));
            }
        }
        BridgeCache cache = new BridgeCache(ctx.gameDir());
        BridgeCache.State lastState = cache.readState();

        // crash guard: what crashed the last launch is switched off before anything is decided
        CrashGuard guard = new CrashGuard(cache.dir(), ctx.gameDir());
        Map<String, String> quarantine = Map.of();
        Set<String> quarantinedIds = Set.of();
        if (ctx.config().crashGuard()) {
            try {
                List<String> guardLog = new ArrayList<>();
                for (CrashGuard.Blame b : guard.review(guardLog)) {
                    LOG.warn("Neo Tinkers' addon bridge: {} crashed the last launch and is switched off: {} ({})", b.addon().file(), b.why(), b.evidence());
                }
                guardLog.forEach(l -> LOG.info("Neo Tinkers' addon bridge: {}", l));
                quarantine = guard.reasons();
                quarantinedIds = guard.quarantinedIds();
            } catch (Throwable t) {
                LOG.warn("Neo Tinkers' addon bridge: the crash guard could not read the last launch", t);
            }
        }

        Path runtime = null;
        String runtimeSha = null;
        try {
            byte[] bytes = runtimeBytes();
            if (bytes != null) {
                runtimeSha = Hashing.sha256(bytes);
                runtime = cache.dir().resolve("runtime").resolve("neotinkers-legacy-runtime-" + runtimeSha.substring(0, 16) + ".jar");
                if (!BridgeCache.usable(runtime)) {
                    BridgeCache.writeAtomic(runtime, bytes);
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.warn("Neo Tinkers' addon bridge: the legacy runtime could not be prepared, addons with code stay off", e);
            runtime = null;
        }
        Path mappingDir = cache.dir().resolve("mappings");
        BridgeCore.MappingSource mappings = () -> {
            MappingProvider provider = new MappingProvider(mappingDir, Downloader.http(), null);
            var table = provider.get();
            for (String event : provider.events()) {
                LOG.info("Neo Tinkers' addon bridge: mappings: {}", event);
            }
            return table;
        };
        BridgeCore.Outcome out = new BridgeCore().run(new BridgeCore.Input(ctx.claimed(), ctx.config(), nativeMods, cache,
                ctx.dedicatedServer(), ctx.shellVersion(), runtime, runtimeSha, mappings, classpath(),
                ctx.loadedMods().stream().<neotinkers.bridge.translator.verify.ClassSource>map(ModFileSource::new).toList(), quarantine));
        for (String line : out.log()) {
            LOG.info("Neo Tinkers' addon bridge: {}", line);
        }

        List<String> lateWarnings = new ArrayList<>();
        List<BridgeCore.Decision> added = addMods(ctx, out.needsRuntime() ? runtime : null, out.loaded(), lateWarnings);
        for (String w : lateWarnings) {
            // always shown: this is new information even when the other warnings are unchanged
            ctx.pipeline().addIssue(ModLoadingIssue.warning(w));
        }
        List<String> warnings = new ArrayList<>(out.warnings());
        if (added.size() != out.loaded().size() && !out.loaded().isEmpty()) {
            // the general warning names what really runs, not what was left out at the last step
            warnings.remove(Messages.running(out.loaded().stream().map(BridgeCore.Decision::displayName).toList()));
            if (!added.isEmpty()) {
                warnings.add(0, Messages.running(added.stream().map(BridgeCore.Decision::displayName).toList()));
            }
        }
        for (String w : warnings) {
            if (out.warningsAsIssues()) {
                ctx.pipeline().addIssue(ModLoadingIssue.warning(w));
            } else {
                LOG.warn("Neo Tinkers' addon bridge: {}", w);
            }
        }

        // world guard: worlds that would lose bridged addon content are backed up before any of them can open
        if (ctx.config().backupWorlds()) {
            try {
                Set<String> watched = new TreeSet<>(lastState.loaded().keySet());
                Map<String, String> names = new LinkedHashMap<>(lastState.loaded());
                for (BridgeCore.Decision d : out.decisions()) {
                    watched.addAll(d.modIds());
                    d.modIds().forEach(id -> names.put(id, d.displayName()));
                }
                watched.addAll(quarantinedIds);
                watched.removeAll(nativeMods.keySet());
                Set<String> loadedNow = new TreeSet<>(nativeMods.keySet());
                added.forEach(d -> loadedNow.addAll(d.modIds()));
                List<String> worldLog = new ArrayList<>();
                List<String> backups = WorldGuard.run(ctx.gameDir(), ctx.dedicatedServer(), watched, loadedNow, names, cache.dir(), worldLog);
                worldLog.forEach(l -> LOG.info("Neo Tinkers' addon bridge: {}", l));
                backups.forEach(w -> ctx.pipeline().addIssue(ModLoadingIssue.warning(w)));
            } catch (Throwable t) {
                LOG.warn("Neo Tinkers' addon bridge: the world guard failed", t);
            }
        }

        // crash guard: remember what this launch runs, and NeoForge's loading errors at exit
        if (ctx.config().crashGuard()) {
            try {
                List<CrashGuard.Addon> journal = added.stream().filter(d -> d.key() != null)
                        .map(d -> new CrashGuard.Addon(d.key(), d.fileName(), d.displayName(), d.modIds(), d.translated())).toList();
                guard.writeJournal(launch, journal);
                if (!journal.isEmpty()) {
                    guard.installExitDump(launch, Engine::loadingErrors);
                }
            } catch (Throwable t) {
                LOG.warn("Neo Tinkers' addon bridge: the crash guard could not start", t);
            }
        }
        LOG.info("Neo Tinkers' addon bridge: {} legacy addon(s) loaded from {} claimed jar(s) in {} ms (target {})", added.size(),
                ctx.claimed().size(), (System.nanoTime() - start) / 1_000_000, out.fingerprint());
    }

    /** NeoForge's loading errors as crash guard text blocks (runs in the exit hook). */
    private static List<String> loadingErrors() {
        List<String> out = new ArrayList<>();
        for (ModLoadingIssue i : ModLoader.getLoadingErrors()) {
            Path file = i.affectedModFile() != null ? i.affectedModFile().getFilePath() : i.affectedPath();
            out.add(CrashGuard.issueBlock(i.translationKey(), i.translationArgs(), i.affectedMod() == null ? null : i.affectedMod().getModId(),
                    file, i.cause()));
        }
        return out;
    }

    /**
     * Adds the legacy runtime and the translated addons to the game. Every jar is read first and checked against what is
     * already in the game; NeoForge stops the whole game on a jar it cannot read, on two modules with one name or one
     * package, and on a required mod that is missing, so such a jar is left out with a warning instead, together with
     * every addon that needs it. Returns the addons actually added.
     */
    static List<BridgeCore.Decision> addMods(EngineContext ctx, Path runtime, List<BridgeCore.Decision> loaded, List<String> warnings) {
        Owners owners = Owners.of(ctx.loadedMods());
        Set<String> present = new java.util.HashSet<>();
        for (IModFile f : ctx.loadedMods()) {
            f.getModInfos().forEach(m -> present.add(m.getModId()));
        }
        IModFile runtimeFile = null;
        if (runtime != null) {
            try {
                runtimeFile = read(ctx, runtime);
                String clash = owners.clash(runtimeFile);
                if (clash != null) {
                    throw new IllegalStateException(clash);
                }
                owners.claim(runtimeFile, "Neo Tinkers' Legacy Runtime");
            } catch (Throwable t) {
                LOG.error("Neo Tinkers' addon bridge: the legacy runtime {} cannot be added, addons with code stay off", runtime, t);
                runtimeFile = null;
            }
        }
        if (runtimeFile != null) {
            runtimeFile.getModInfos().forEach(m -> present.add(m.getModId()));
        }
        Map<BridgeCore.Decision, IModFile> files = new LinkedHashMap<>();
        Map<BridgeCore.Decision, String> refused = new LinkedHashMap<>();
        for (BridgeCore.Decision d : loaded) {
            try {
                IModFile f = read(ctx, d.translated());
                String clash = owners.clash(f);
                if (clash != null) {
                    refused.put(d, clash);
                    continue;
                }
                owners.claim(f, d.displayName());
                files.put(d, f);
                f.getModInfos().forEach(m -> present.add(m.getModId()));
            } catch (Throwable t) {
                LOG.error("Neo Tinkers' addon bridge: NeoForge did not accept {} (translated from {})", d.translated(), d.fileName(), t);
                refused.put(d, null);
            }
        }
        // required mods that are not there (a refused addon, the runtime) and declared incompatibilities that are
        boolean changed = true;
        while (changed) {
            changed = false;
            for (var it = files.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                String problem = dependencyProblem(e.getValue(), present);
                if (problem != null) {
                    it.remove();
                    e.getValue().getModInfos().forEach(m -> present.remove(m.getModId()));
                    refused.put(e.getKey(), problem);
                    changed = true;
                }
            }
        }
        if (runtimeFile != null && files.keySet().stream().anyMatch(BridgeCore.Decision::code)) {
            if (!ctx.pipeline().addModFile(runtimeFile)) {
                LOG.error("Neo Tinkers' addon bridge: NeoForge did not take the legacy runtime {}", runtime);
            } else {
                LOG.info("Neo Tinkers' addon bridge: added the legacy runtime for addons with code");
            }
        }
        List<BridgeCore.Decision> added = new ArrayList<>();
        for (var e : files.entrySet()) {
            if (ctx.pipeline().addModFile(e.getValue())) {
                added.add(e.getKey());
            } else {
                refused.put(e.getKey(), null);
            }
        }
        for (var e : refused.entrySet()) {
            BridgeCore.Decision d = e.getKey();
            warnings.add(e.getValue() == null ? Messages.refused(d.displayName(), d.fileName()) : Messages.leftOut(d.displayName(), d.fileName(), e.getValue()));
        }
        return added;
    }

    private static IModFile read(EngineContext ctx, Path jar) {
        IModFile f = ctx.pipeline().readModFile(JarContents.of(jar), ModFileDiscoveryAttributes.DEFAULT);
        if (f == null) {
            throw new IllegalStateException("no mod file reader accepted " + jar);
        }
        return f;
    }

    /** A required dependency nobody provides, or an installed mod the file says it is incompatible with; null if fine. */
    private static String dependencyProblem(IModFile f, Set<String> present) {
        for (IModInfo m : f.getModInfos()) {
            for (IModInfo.ModVersion v : m.getDependencies()) {
                if (v.getSide() != null && !v.getSide().isCorrectSide()) {
                    continue; // as FML: a client side dependency does not count on a dedicated server
                }
                String id = v.getModId();
                if (v.getType() == IModInfo.DependencyType.REQUIRED && !present.contains(id)) {
                    return "it needs " + id + ", which could not be loaded";
                }
                if (v.getType() == IModInfo.DependencyType.INCOMPATIBLE && present.contains(id)) {
                    return "it declares itself incompatible with " + id + ", which is installed";
                }
            }
        }
        return null;
    }

    /** Which module already has each package and module name: the game's mods and libraries and the layers below them. */
    static final class Owners {
        private final Map<String, String> packages = new java.util.HashMap<>();
        private final Map<String, String> modules = new java.util.HashMap<>();

        static Owners of(List<IModFile> files) {
            Owners o = new Owners();
            for (IModFile f : files) {
                try {
                    o.claim(f, f.getFileName());
                } catch (Throwable ignored) {
                    // a file FML can read later is not ours to judge
                }
            }
            java.util.Set<ModuleLayer> layers = new java.util.LinkedHashSet<>();
            collect(BridgeEngine.class.getModule().getLayer(), layers);
            collect(ModuleLayer.boot(), layers);
            for (ModuleLayer l : layers) {
                for (Module m : l.modules()) {
                    o.modules.putIfAbsent(m.getName(), m.getName());
                    for (String p : m.getPackages()) {
                        o.packages.putIfAbsent(p, m.getName());
                    }
                }
            }
            return o;
        }

        private static void collect(ModuleLayer l, java.util.Set<ModuleLayer> out) {
            if (l != null && out.add(l)) {
                l.parents().forEach(p -> collect(p, out));
            }
        }

        /** Why this file would stop the game next to what is there, or null. */
        String clash(IModFile f) {
            var jar = f.getSecureJar();
            String name = jar.name();
            if (name != null && modules.containsKey(name)) {
                return "its Java module name " + name + " is already used by " + modules.get(name);
            }
            for (String p : jar.moduleDataProvider().descriptor().packages()) {
                String owner = packages.get(p);
                if (owner != null) {
                    return "its Java package " + p + " is already in " + owner + ", and NeoForge cannot load two jars with the same package";
                }
            }
            return null;
        }

        void claim(IModFile f, String label) {
            var jar = f.getSecureJar();
            if (jar.name() != null) {
                modules.putIfAbsent(jar.name(), label);
            }
            for (String p : jar.moduleDataProvider().descriptor().packages()) {
                packages.putIfAbsent(p, label);
            }
        }
    }

    /** Library jars of the running game (launch class path and module path), for verifying translated code. */
    private static List<Path> classpath() {
        LinkedHashSet<Path> out = new LinkedHashSet<>();
        String cp = System.getProperty("legacyClassPath", System.getProperty("java.class.path", ""));
        String mp = System.getProperty("jdk.module.path", "");
        for (String e : (cp + File.pathSeparator + mp).split(File.pathSeparator)) {
            if (e.endsWith(".jar")) {
                Path p = Path.of(e).toAbsolutePath();
                if (Files.isRegularFile(p)) {
                    out.add(p);
                }
            }
        }
        return new ArrayList<>(out);
    }

    /** The legacy runtime mod jar bundled inside the engine jar, or null in builds without it. */
    private static byte[] runtimeBytes() throws IOException {
        try (InputStream in = Engine.class.getClassLoader().getResourceAsStream("neotinkers/bridge/engine/legacy-runtime.jar")) {
            return in == null ? null : in.readAllBytes();
        }
    }

    private static void logPlatform() {
        StringBuilder sb = new StringBuilder();
        for (String c : PLATFORM_CLASSES) {
            String where;
            try {
                Class<?> k = Class.forName(c, false, Engine.class.getClassLoader());
                where = k.getClassLoader() == Engine.class.getClassLoader() ? "engine jar" : "platform";
            } catch (ClassNotFoundException | LinkageError e) {
                where = "missing";
            }
            sb.append(c.substring(c.lastIndexOf('.') + 1)).append('=').append(where).append(' ');
        }
        LOG.info("Neo Tinkers' addon bridge: libraries {}", sb.toString().trim());
    }
}
