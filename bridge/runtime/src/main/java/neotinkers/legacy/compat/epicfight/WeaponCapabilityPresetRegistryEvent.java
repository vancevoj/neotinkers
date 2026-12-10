package neotinkers.legacy.compat.epicfight;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

import java.util.Map;
import java.util.function.Function;

/**
 * Epic Fight 20.x's {@code WeaponCapabilityPresetRegistryEvent} (mod bus), posted when 21.17 posts its own on its registry
 * hook. Presets put in the map are the ones Epic Fight registers.
 */
public class WeaponCapabilityPresetRegistryEvent extends Event implements IModBusEvent {
    @SuppressWarnings("rawtypes")
    private final Map typeEntry;

    @SuppressWarnings("rawtypes")
    public WeaponCapabilityPresetRegistryEvent(Map typeEntry) {
        this.typeEntry = typeEntry;
    }

    @SuppressWarnings("unchecked")
    public Map<ResourceLocation, Function<Item, ?>> getTypeEntry() {
        return typeEntry;
    }
}
