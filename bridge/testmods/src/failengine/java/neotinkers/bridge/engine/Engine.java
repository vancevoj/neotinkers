package neotinkers.bridge.engine;

import neotinkers.bridge.shell.BridgeEngine;
import neotinkers.bridge.shell.EngineContext;

/** Test only (P2 gate R8): an engine that always fails, packaged into a test shell jar, never into a shipped one. */
public final class Engine implements BridgeEngine {
    @Override
    public void run(EngineContext context) {
        throw new IllegalStateException("injected engine failure for the P2 gate");
    }
}
