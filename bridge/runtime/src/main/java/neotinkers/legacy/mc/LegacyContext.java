package neotinkers.legacy.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Context that 1.21.1 passes as a parameter and 1.20.1 code never had: the registry lookup. Override bridges stash the
 * provider they receive ({@code pushRegistries}); helpers ask for the registries of the side they run on.
 */
public final class LegacyContext {
    private static final ThreadLocal<HolderLookup.Provider> STASHED = new ThreadLocal<>();
    private static RegistryAccess builtin;

    private LegacyContext() {
    }

    /** Called by override bridges (block entity load/save, update tags) with the provider they were given. */
    public static void pushRegistries(HolderLookup.Provider registries) {
        STASHED.set(registries);
    }

    /** Registries of the current side: the server on the server thread, else the client level, else the last stashed. */
    public static HolderLookup.Provider registries() {
        RegistryAccess live = live();
        if (live != null) {
            return live;
        }
        HolderLookup.Provider stashed = STASHED.get();
        if (stashed != null) {
            return stashed;
        }
        if (builtin == null) {
            builtin = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        }
        return builtin;
    }

    /** Full registry access of the current side, or null before a world exists. */
    public static RegistryAccess live() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.isSameThread()) {
            return server.registryAccess();
        }
        if (FMLEnvironment.dist.isClient()) {
            RegistryAccess client = Client.registries();
            if (client != null) {
                return client;
            }
        }
        return server != null ? server.registryAccess() : null;
    }

    /** Only loaded on the client. */
    private static final class Client {
        static RegistryAccess registries() {
            Minecraft mc = Minecraft.getInstance();
            return mc.level != null ? mc.level.registryAccess() : null;
        }
    }
}
