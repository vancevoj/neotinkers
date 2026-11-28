package neotinkers.legacy.forge.client.gui.overlay;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Forge's {@code IGuiOverlay}: one HUD element. Overlays registered through {@code RegisterGuiOverlaysEvent} become
 * NeoForge GUI layers (see {@code neotinkers.legacy.forge.client.LegacyOverlays}).
 */
@FunctionalInterface
public interface IGuiOverlay {
    void render(ForgeGui gui, GuiGraphics guiGraphics, float partialTick, int screenWidth, int screenHeight);
}
