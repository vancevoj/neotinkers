package neotinkers.bridge.shell;

import java.nio.file.Path;
import java.util.List;

/**
 * Hands the candidate phase result to the dependency phase. FML creates each locator through ServiceLoader, so the
 * two locators cannot share an instance; this holder is the shell's only static state and lives in the service
 * layer of a single game launch.
 */
final class ShellState {
    static final ShellState INSTANCE = new ShellState();

    private volatile List<Path> claimed = List.of();
    private volatile ShellConfig config = ShellConfig.defaults();
    private volatile Path shellRoot;
    private volatile long scanNanos;
    private volatile boolean active;

    private ShellState() {
    }

    synchronized void claimed(List<Path> paths, ShellConfig cfg, Path root, long nanos, boolean active) {
        this.active = active;
        this.claimed = List.copyOf(paths);
        this.config = cfg;
        this.shellRoot = root;
        this.scanNanos = nanos;
    }

    List<Path> claimed() {
        return claimed;
    }

    ShellConfig config() {
        return config;
    }

    Path shellRoot() {
        return shellRoot;
    }

    long scanNanos() {
        return scanNanos;
    }

    /** True when the bridge is switched on for this launch (config and launch flag). */
    boolean active() {
        return active;
    }

    /**
     * True when the previous launch loaded legacy addons (the engine's state file lists them). The engine then also runs
     * with no addon claimed, so removing the last addon still warns and backs up the worlds that had it.
     */
    static boolean lastLaunchLoadedAddons(Path gameDir) {
        Path state = gameDir.resolve(".cache").resolve("legacybridge").resolve("state.toml");
        try {
            if (!java.nio.file.Files.isRegularFile(state)) {
                return false;
            }
            Object loaded = neotinkers.bridge.translator.toml.Toml.parse(
                    java.nio.file.Files.readString(state, java.nio.charset.StandardCharsets.UTF_8)).get("loaded");
            return loaded instanceof java.util.Map<?, ?> m && !m.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }
}
