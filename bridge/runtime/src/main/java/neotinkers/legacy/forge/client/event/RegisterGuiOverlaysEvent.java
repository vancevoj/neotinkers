package neotinkers.legacy.forge.client.event;

import neotinkers.legacy.forge.client.gui.overlay.IGuiOverlay;
import neotinkers.legacy.forge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.event.IModBusEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Forge's {@code RegisterGuiOverlaysEvent} (mod bus). Posted to every mod during NeoForge's
 * {@code RegisterGuiLayersEvent}; the registrations are collected here and then registered as NeoForge layers in the
 * same order (see {@code LegacyOverlays}). Ids given as strings belong to the mod the event is delivered to.
 */
public class RegisterGuiOverlaysEvent extends Event implements IModBusEvent {
    /** Where an overlay goes. */
    public enum Order {
        BELOW_ALL, BELOW, ABOVE, ABOVE_ALL
    }

    /** One registration, {@code other} is the NeoForge layer id it is ordered against (null for the ALL orders). */
    public record Registration(Order order, @Nullable ResourceLocation other, ResourceLocation id, IGuiOverlay overlay) {
    }

    private final List<Registration> registrations = new ArrayList<>();

    public void registerBelowAll(String id, IGuiOverlay overlay) {
        add(Order.BELOW_ALL, null, id, overlay);
    }

    public void registerBelow(ResourceLocation other, String id, IGuiOverlay overlay) {
        add(Order.BELOW, other, id, overlay);
    }

    public void registerAbove(ResourceLocation other, String id, IGuiOverlay overlay) {
        add(Order.ABOVE, other, id, overlay);
    }

    public void registerAboveAll(String id, IGuiOverlay overlay) {
        add(Order.ABOVE_ALL, null, id, overlay);
    }

    private void add(Order order, @Nullable ResourceLocation other, String id, IGuiOverlay overlay) {
        ResourceLocation key = ResourceLocation.fromNamespaceAndPath(ModLoadingContext.get().getActiveNamespace(), id);
        registrations.add(new Registration(order, other == null ? null : VanillaGuiOverlay.layerId(other), key, overlay));
    }

    public List<Registration> registrations() {
        return registrations;
    }
}
