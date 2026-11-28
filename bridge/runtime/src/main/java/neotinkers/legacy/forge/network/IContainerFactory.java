package neotinkers.legacy.forge.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/**
 * Forge's {@code IContainerFactory}: builds a menu on the client from the extra data the server wrote. NeoForge's twin
 * reads a {@code RegistryFriendlyByteBuf}, so addon lambdas (compiled against this shape) are adapted by
 * {@link LegacyMenus#create}.
 */
@FunctionalInterface
public interface IContainerFactory<T extends AbstractContainerMenu> extends MenuType.MenuSupplier<T> {
    T create(int windowId, Inventory inv, FriendlyByteBuf data);

    @Override
    default T create(int windowId, Inventory inv) {
        return create(windowId, inv, null);
    }
}
