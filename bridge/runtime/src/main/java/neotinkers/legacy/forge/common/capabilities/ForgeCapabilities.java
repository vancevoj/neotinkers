package neotinkers.legacy.forge.common.capabilities;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Forge's {@code ForgeCapabilities}, each tied to the NeoForge block, entity and item capabilities of the same handler
 * type, so a legacy lookup asks NeoForge's capability system.
 */
public final class ForgeCapabilities {
    private ForgeCapabilities() {
    }

    public static final Capability<IItemHandler> ITEM_HANDLER = new Capability<>("net.neoforged.neoforge.items.IItemHandler",
            Capabilities.ItemHandler.BLOCK, Capabilities.ItemHandler.ENTITY_AUTOMATION, Capabilities.ItemHandler.ENTITY,
            Capabilities.ItemHandler.ITEM, null);
    public static final Capability<IFluidHandler> FLUID_HANDLER = new Capability<>("net.neoforged.neoforge.fluids.capability.IFluidHandler",
            Capabilities.FluidHandler.BLOCK, Capabilities.FluidHandler.ENTITY, null, null, null);
    public static final Capability<IFluidHandlerItem> FLUID_HANDLER_ITEM = new Capability<>("net.neoforged.neoforge.fluids.capability.IFluidHandlerItem",
            null, null, null, Capabilities.FluidHandler.ITEM, null);
    public static final Capability<IEnergyStorage> ENERGY = new Capability<>("net.neoforged.neoforge.energy.IEnergyStorage",
            Capabilities.EnergyStorage.BLOCK, Capabilities.EnergyStorage.ENTITY, null, Capabilities.EnergyStorage.ITEM, null);
}
