package neotinkers.bridge.engine;

import net.neoforged.fml.ModLoadingIssue;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.locating.IModFile;
import net.neoforged.neoforgespi.locating.IncompatibleFileReporting;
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
        logPlatform();
        Map<String, String> nativeMods = new LinkedHashMap<>();
        for (IModFile f : ctx.loadedMods()) {
            for (IModInfo m : f.getModInfos()) {
                nativeMods.putIfAbsent(m.getModId(), String.valueOf(m.getVersion()));
            }
        }
        BridgeCache cache = new BridgeCache(ctx.gameDir());
        VerifiedList verified = VerifiedList.load(Engine.class.getClassLoader());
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
                ctx.dedicatedServer(), ctx.shellVersion(), verified, runtime, runtimeSha, mappings, classpath(),
                ctx.loadedMods().stream().<neotinkers.bridge.translator.verify.ClassSource>map(ModFileSource::new).toList()));
        for (String line : out.log()) {
            LOG.info("Neo Tinkers' addon bridge: {}", line);
        }
        if (out.needsRuntime() && runtime != null) {
            if (ctx.pipeline().addPath(runtime, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR).isEmpty()) {
                LOG.error("Neo Tinkers' addon bridge: NeoForge did not accept the legacy runtime {}", runtime);
            } else {
                LOG.info("Neo Tinkers' addon bridge: added the legacy runtime for addons with code");
            }
        }
        for (BridgeCore.Decision d : out.loaded()) {
            if (ctx.pipeline().addPath(d.translated(), ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR).isEmpty()) {
                // always shown: this is new information even when the other warnings are unchanged
                LOG.error("Neo Tinkers' addon bridge: NeoForge did not accept {} (translated from {})", d.translated(), d.fileName());
                ctx.pipeline().addIssue(ModLoadingIssue.warning(Messages.refused(d.displayName(), d.fileName())));
            }
        }
        for (String w : out.warnings()) {
            if (out.warningsAsIssues()) {
                ctx.pipeline().addIssue(ModLoadingIssue.warning(w));
            } else {
                LOG.warn("Neo Tinkers' addon bridge: {}", w);
            }
        }
        LOG.info("Neo Tinkers' addon bridge: {} of {} claimed addon(s) loaded in {} ms (target {})", out.loaded().size(),
                ctx.claimed().size(), (System.nanoTime() - start) / 1_000_000, out.fingerprint());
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
