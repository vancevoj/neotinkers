package neotinkers.legacy.mc;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

/** Client screen and widget calls that changed in 1.21.1. Client only. */
public final class LegacyGui {
    private LegacyGui() {
    }

    /** Horizontal scroll for bridged legacy scroll calls (1.20.1 only knew vertical scrolling). */
    public static double noScroll() {
        return 0;
    }

    public static boolean mouseScrolled(GuiEventListener listener, double mouseX, double mouseY, double delta) {
        return listener.mouseScrolled(mouseX, mouseY, 0, delta);
    }

    /**
     * Legacy screens drew their background by hand at the start of {@code render}. 1.21.1 screens already draw it
     * (with a blur that may only run once per frame), so only the plain dark tint is drawn here.
     */
    public static void renderBackground(Screen screen, GuiGraphics graphics) {
        screen.renderTransparentBackground(graphics);
    }

    /**
     * {@code super.render(...)} of a legacy screen that reaches {@code Screen.render}: 1.20.1 drew only the renderables
     * there, 1.21.1 draws the (blurred) background first, which would blur everything the screen drew before the call.
     */
    public static void screenRender(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        for (net.minecraft.client.gui.components.Renderable renderable : screen.renderables) {
            renderable.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    public static void moveCursorToEnd(EditBox box) {
        box.moveCursorToEnd(false);
    }

    public static void moveCursorToStart(EditBox box) {
        box.moveCursorToStart(false);
    }
}
