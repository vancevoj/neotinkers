package neotinkers.bridge.shell;

/**
 * Implemented by the engine class inside the nested engine jar ({@value #ENGINE_CLASS}). The shell loads it with
 * {@link EngineClassLoader} only when at least one legacy addon was claimed.
 */
public interface BridgeEngine {
    String ENGINE_CLASS = "neotinkers.bridge.engine.Engine";

    /** Translates and adds the claimed addons; may throw, the shell catches everything. */
    void run(EngineContext context) throws Exception;
}
