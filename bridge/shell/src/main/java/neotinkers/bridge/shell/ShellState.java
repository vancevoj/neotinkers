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

    private ShellState() {
    }

    synchronized void claimed(List<Path> paths, ShellConfig cfg, Path root, long nanos) {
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
}
