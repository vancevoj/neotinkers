package neotinkers.legacy.forge.network;

/**
 * Forge's {@code PlayMessages}. Only its type survives: 1.20.1 entity types named {@link SpawnEntity} in their client
 * factory, which NeoForge 21.1 has no use for (entities spawn through their own packet).
 */
public final class PlayMessages {
    private PlayMessages() {
    }

    /** Forge's spawn message; never created, entity client factories are ignored */
    public static final class SpawnEntity {
        private SpawnEntity() {
        }
    }
}
