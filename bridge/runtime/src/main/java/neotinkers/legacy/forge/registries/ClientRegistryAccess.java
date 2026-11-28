package neotinkers.legacy.forge.registries;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.RegistryAccess;
import org.jetbrains.annotations.Nullable;

/** Client only: the registry access of the current connection, or null when not connected. */
final class ClientRegistryAccess {
    private ClientRegistryAccess() {
    }

    @Nullable
    static RegistryAccess get() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection == null ? null : connection.registryAccess();
    }
}
