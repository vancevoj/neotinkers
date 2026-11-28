package neotinkers.legacy.forge.registries;

import net.minecraft.core.RegistryAccess;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * The registry access of the running game, for the data driven registries Forge exposed as static registries: the
 * server's when one runs in this process, else the client connection's.
 */
public final class LegacyRegistryAccess {
    private LegacyRegistryAccess() {
    }

    public static RegistryAccess current() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            return server.registryAccess();
        }
        if (FMLEnvironment.dist.isClient()) {
            RegistryAccess client = ClientRegistryAccess.get();
            if (client != null) {
                return client;
            }
        }
        throw new IllegalStateException("data driven registries are only available while a world is loaded");
    }
}
