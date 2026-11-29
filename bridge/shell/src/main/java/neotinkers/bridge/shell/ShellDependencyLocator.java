package neotinkers.bridge.shell;

import net.neoforged.fml.ModLoadingIssue;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.locating.IDependencyLocator;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;

/**
 * Dependency phase, after every other locator (FML's jar-in-jar locator, Connector). Does nothing at all, and
 * loads no engine class, when no legacy addon was claimed. Otherwise opens the engine jar with a private loader
 * and runs it inside a catch-all: if the engine fails, the game starts with Neo Tinkers' and without legacy addons,
 * and one warning names every claimed jar so none of them disappears silently.
 */
public final class ShellDependencyLocator implements IDependencyLocator {
    static final int PRIORITY = LOWEST_SYSTEM_PRIORITY - 100;
    private static final Logger LOG = LoggerFactory.getLogger("NeoTinkersBridge");

    @Override
    public void scanMods(List<IModFile> loadedMods, IDiscoveryPipeline pipeline) {
        ShellState state = ShellState.INSTANCE;
        List<Path> claimed = state.claimed();
        if (claimed.isEmpty()) {
            return;
        }
        try {
            EngineClassLoader loader = NestedJars.engineLoader(state.shellRoot(), ShellDependencyLocator.class.getClassLoader());
            BridgeEngine engine = (BridgeEngine) loader.loadClass(BridgeEngine.ENGINE_CLASS).getDeclaredConstructor().newInstance();
            String version = NestedJars.shellProperties(state.shellRoot()).getProperty("shell.version", "unknown");
            engine.run(new EngineContext(claimed, state.config(), loadedMods, pipeline, FMLPaths.GAMEDIR.get(),
                    FMLLoader.getDist().isDedicatedServer(), version));
        } catch (Throwable t) {
            LOG.error("Neo Tinkers' addon bridge failed; starting without legacy addons", t);
            pipeline.addIssue(ModLoadingIssue.warning(ShellText.engineFailed(claimed, t)).withCause(t));
        }
    }

    @Override
    public int getPriority() {
        return PRIORITY;
    }

    @Override
    public String toString() {
        return "neotinkers-bridge";
    }
}
