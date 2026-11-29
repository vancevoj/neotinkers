package neotinkers.legacy.mantle;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;
import slimeknights.mantle.registration.deferred.MenuTypeDeferredRegister;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** Mantle 1.20.1 members Neo Mantle changed. */
public final class LegacyMantle {
    private LegacyMantle() {
    }

    /** {@code MenuTypeDeferredRegister.register(name, factory)} with Forge's container factory */
    public static <C extends AbstractContainerMenu> DeferredHolder<? super MenuType<C>, MenuType<C>> registerMenu(MenuTypeDeferredRegister register,
            String name, neotinkers.legacy.forge.network.IContainerFactory<C> factory) {
        return register.register(name, (windowId, inv, data) -> factory.create(windowId, inv, data));
    }

    /** Mantle 1.20.1 {@code InventoryBlockEntity.itemHandlerCap}: capabilities are registered per block entity type now */
    private static final Map<Object, Object> ITEM_HANDLER_CAPS = Collections.synchronizedMap(new WeakHashMap<>());

    public static neotinkers.legacy.forge.common.util.LazyOptional<?> itemHandlerCap(slimeknights.mantle.block.entity.InventoryBlockEntity entity) {
        Object cap = ITEM_HANDLER_CAPS.get(entity);
        return cap instanceof neotinkers.legacy.forge.common.util.LazyOptional<?> l ? l : neotinkers.legacy.forge.common.util.LazyOptional.empty();
    }

    public static void setItemHandlerCap(slimeknights.mantle.block.entity.InventoryBlockEntity entity, neotinkers.legacy.forge.common.util.LazyOptional<?> cap) {
        ITEM_HANDLER_CAPS.put(entity, cap);
    }
}
