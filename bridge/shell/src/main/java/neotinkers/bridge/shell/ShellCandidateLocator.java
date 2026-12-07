package neotinkers.bridge.shell;

import net.neoforged.fml.ModLoadingIssue;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.ILaunchContext;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFileCandidateLocator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;

/**
 * Candidate phase. Runs before ModsFolderLocator (priority {@value #PRIORITY} against its default 0):
 * <ol>
 *   <li>adds the nested Neo Tinkers' mod first and unconditionally, whatever the config says;</li>
 *   <li>when Slime Knights' Mantle and Neo Mantle are both installed, moves official Mantle and the mods that use it
 *       aside ({@link OfficialMantle}), so both Mantles load;</li>
 *   <li>unless the bridge is switched off, claims legacy Tinkers addons in mods/ by marking them located, so
 *       ModsFolderLocator skips them instead of reporting them as Forge mods.</li>
 * </ol>
 * Never throws: a failure while claiming only means nothing is claimed and NeoForge warns as usual.
 */
public final class ShellCandidateLocator implements IModFileCandidateLocator {
    static final int PRIORITY = 500;
    private static final Logger LOG = LoggerFactory.getLogger("NeoTinkersBridge");

    @Override
    public void findCandidates(ILaunchContext context, IDiscoveryPipeline pipeline) {
        Path root = null;
        try {
            root = NestedJars.shellRoot();
            if (NestedJars.addNeoTinkers(root, pipeline).isEmpty()) {
                LOG.error("Neo Tinkers' was not accepted from {}", root);
            }
        } catch (Throwable t) {
            LOG.error("Neo Tinkers' could not be loaded from the shell jar", t);
            pipeline.addIssue(ModLoadingIssue.error(ShellText.neoTinkersMissing(t)).withCause(t));
        }
        try {
            long start = System.nanoTime();
            ShellConfig config = ShellConfig.load(FMLPaths.CONFIGDIR.get());
            if (config.problem() != null) {
                pipeline.addIssue(ModLoadingIssue.warning(ShellText.configProblem(config.problem())));
            }
            // official Mantle is not a legacy addon: it is moved aside whether the bridge is on or off
            if (config.officialMantle()) {
                OfficialMantle.run(context, pipeline, FMLPaths.MODSDIR.get(), FMLPaths.GAMEDIR.get());
            }
            if (!config.enabled() || ShellConfig.launchFlagOff(System.getProperty(ShellConfig.LAUNCH_FLAG))) {
                LOG.info("Neo Tinkers' addon bridge is switched off ({}); legacy addons are left to NeoForge",
                        config.enabled() ? "-D" + ShellConfig.LAUNCH_FLAG + "=false" : "config enabled = false");
                ShellState.INSTANCE.claimed(List.of(), config, root, System.nanoTime() - start, false);
                return;
            }
            List<Path> claimed = ClaimScanner.scan(FMLPaths.MODSDIR.get(), context::isLocated);
            for (Path p : claimed) {
                context.addLocated(p);
            }
            long nanos = System.nanoTime() - start;
            ShellState.INSTANCE.claimed(claimed, config, root, nanos, true);
            LOG.info("Neo Tinkers' addon bridge claimed {} legacy addon jar(s) in {} ms", claimed.size(), nanos / 1_000_000);
        } catch (Throwable t) {
            LOG.error("Neo Tinkers' addon bridge could not scan the mods folder; legacy addons are left to NeoForge", t);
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
