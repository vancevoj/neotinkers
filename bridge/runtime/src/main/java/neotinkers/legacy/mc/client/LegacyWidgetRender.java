package neotinkers.legacy.mc.client;

import net.minecraft.client.gui.GuiGraphics;

/**
 * A translated 1.20.1 widget that overrode {@code AbstractWidget.render}, final in 1.21.1. The override is renamed to this
 * method and {@code AbstractWidget.render} calls it instead of its own body, so it runs exactly where it ran on Forge.
 */
public interface LegacyWidgetRender {
    void neotinkers$render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick);
}
