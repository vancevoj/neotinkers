package neotinkers.bridge.shell;

import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFile;

import java.nio.file.Path;
import java.util.List;

/**
 * Everything the engine gets from the shell for one launch.
 *
 * @param claimed         legacy addon jars claimed in the candidate phase, in mods folder order
 * @param config          the bridge config as read by the shell
 * @param loadedMods      mod files FML found so far (Neo Tinkers', Mantle, other mods, their jar-in-jar libraries)
 * @param pipeline        the dependency phase pipeline to add translated addons and warnings to
 * @param gameDir         game directory (the cache lives in .cache/legacybridge below it)
 * @param dedicatedServer true on a dedicated server (warnings are logged every start)
 * @param shellVersion    version of the shell jar, part of the cache key
 */
public record EngineContext(List<Path> claimed, ShellConfig config, List<IModFile> loadedMods, IDiscoveryPipeline pipeline,
                            Path gameDir, boolean dedicatedServer, String shellVersion) {
    public EngineContext {
        claimed = List.copyOf(claimed);
        loadedMods = List.copyOf(loadedMods);
    }
}
