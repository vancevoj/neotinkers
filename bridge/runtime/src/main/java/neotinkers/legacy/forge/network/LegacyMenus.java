package neotinkers.legacy.forge.network;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;

/** {@code IForgeMenuType.create(IContainerFactory)}: a menu type whose client factory reads the server's extra data. */
public final class LegacyMenus {
    private LegacyMenus() {
    }

    public static <T extends AbstractContainerMenu> MenuType<T> create(IContainerFactory<T> factory) {
        return IMenuTypeExtension.create((windowId, inv, data) -> factory.create(windowId, inv, data));
    }
}
