package neotinkers.legacy.forge.client;

import neotinkers.legacy.LegacyRuntime;
import neotinkers.legacy.forge.client.event.RegisterGuiOverlaysEvent;
import neotinkers.legacy.forge.client.event.RenderGuiOverlayEvent;
import neotinkers.legacy.forge.client.gui.overlay.ForgeGui;
import neotinkers.legacy.forge.client.gui.overlay.IGuiOverlay;
import neotinkers.legacy.forge.client.gui.overlay.NamedGuiOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.HashMap;
import java.util.Map;

/**
 * Client only: Forge's HUD overlay API on top of NeoForge's GUI layers. During {@link RegisterGuiLayersEvent} the
 * legacy {@link RegisterGuiOverlaysEvent} is delivered to every mod, and each overlay registered there becomes a layer
 * in the same position. {@link RenderGuiLayerEvent} Pre/Post are re-posted as {@link RenderGuiOverlayEvent} Pre/Post.
 */
public final class LegacyOverlays {
    /** Overlays registered by addons, by layer id; render thread only. */
    private static final Map<ResourceLocation, IGuiOverlay> ADDON_OVERLAYS = new HashMap<>();
    /** The named overlay handed to render events, one per layer id; render thread only. */
    private static final Map<ResourceLocation, NamedGuiOverlay> NAMED = new HashMap<>();

    private LegacyOverlays() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterGuiLayersEvent.class, LegacyOverlays::registerLayers);
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, RenderGuiLayerEvent.Pre.class, e -> {
            RenderGuiOverlayEvent.Pre legacy = NeoForge.EVENT_BUS.post(new RenderGuiOverlayEvent.Pre(Minecraft.getInstance().getWindow(),
                    e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(true), named(e.getName(), e.getLayer())));
            if (legacy.isCanceled()) {
                e.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, RenderGuiLayerEvent.Post.class,
                e -> NeoForge.EVENT_BUS.post(new RenderGuiOverlayEvent.Post(Minecraft.getInstance().getWindow(), e.getGuiGraphics(),
                        e.getPartialTick().getGameTimeDeltaPartialTick(true), named(e.getName(), e.getLayer()))));
    }

    private static void registerLayers(RegisterGuiLayersEvent event) {
        RegisterGuiOverlaysEvent legacy = new RegisterGuiOverlaysEvent();
        ModList.get().forEachModContainer((id, container) -> container.acceptEvent(legacy));
        for (RegisterGuiOverlaysEvent.Registration r : legacy.registrations()) {
            ADDON_OVERLAYS.put(r.id(), r.overlay());
            LayeredDraw.Layer layer = (graphics, delta) -> ForgeGui.get().render(r.overlay(), graphics, delta.getGameTimeDeltaPartialTick(true));
            try {
                switch (r.order()) {
                    case BELOW_ALL -> event.registerBelowAll(r.id(), layer);
                    case BELOW -> event.registerBelow(r.other(), r.id(), layer);
                    case ABOVE -> event.registerAbove(r.other(), r.id(), layer);
                    case ABOVE_ALL -> event.registerAboveAll(r.id(), layer);
                }
            } catch (IllegalArgumentException e) {
                LegacyRuntime.LOG.warn("Overlay {} is ordered against unknown layer {}, drawing it above all others", r.id(), r.other());
                event.registerAboveAll(r.id(), layer);
            }
        }
    }

    private static NamedGuiOverlay named(ResourceLocation name, LayeredDraw.Layer layer) {
        return NAMED.computeIfAbsent(name, id -> {
            IGuiOverlay overlay = ADDON_OVERLAYS.get(id);
            if (overlay == null) {
                overlay = (gui, graphics, partialTick, width, height) -> layer.render(graphics, Minecraft.getInstance().getTimer());
            }
            return new NamedGuiOverlay(id, overlay);
        });
    }
}
