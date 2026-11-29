package neotinkers.legacy.mc.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;

/** 1.20.1 widget members that 1.21.1 changed. */
public final class LegacyWidgets {
    /** The widget whose next render call runs the game's own body (a legacy override calling super.render) */
    private static AbstractWidget bypass;

    private LegacyWidgets() {
    }

    /** {@code super.render(...)} from a legacy override: the game's render body (hover state, renderWidget, tooltip). */
    public static void render(AbstractWidget widget, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        bypass = widget;
        try {
            widget.render(graphics, mouseX, mouseY, partialTick);
        } finally {
            if (bypass == widget) {
                bypass = null;
            }
        }
    }

    /** Called at the start of {@code AbstractWidget.render}: true when the legacy override ran instead of the body. */
    public static boolean renderLegacy(AbstractWidget widget, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (bypass == widget) {
            bypass = null;
            return false;
        }
        if (widget instanceof LegacyWidgetRender legacy) {
            legacy.neotinkers$render(graphics, mouseX, mouseY, partialTick);
            return true;
        }
        return false;
    }
}
