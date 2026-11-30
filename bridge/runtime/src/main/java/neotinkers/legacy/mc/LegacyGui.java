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

    /** The arguments of a 1.20.1 {@code Checkbox(x, y, width, height, message, selected)} after x, y and width, while adapted */
    public record CheckboxArgs(net.minecraft.network.chat.Component message, boolean selected) {
    }

    public static CheckboxArgs checkboxArgs(int height, net.minecraft.network.chat.Component message, boolean selected) {
        return new CheckboxArgs(message, selected);
    }

    public static net.minecraft.network.chat.Component checkboxMessage(CheckboxArgs args) {
        return args.message();
    }

    public static net.minecraft.client.gui.Font checkboxFont(CheckboxArgs args) {
        return net.minecraft.client.Minecraft.getInstance().font;
    }

    public static boolean checkboxSelected(CheckboxArgs args) {
        return args.selected();
    }

    /** 1.20.1 checkboxes had no change listener (subclasses overrode onPress) */
    public static net.minecraft.client.gui.components.Checkbox.OnValueChange checkboxOnChange(CheckboxArgs args) {
        return (box, value) -> {
        };
    }

    /** {@code new Checkbox(x, y, width, height, message, selected)}: built with 1.21.1's builder (the height follows the font). */
    public static net.minecraft.client.gui.components.Checkbox checkbox(int x, int y, int width, int height, net.minecraft.network.chat.Component message,
                                                                        boolean selected) {
        return net.minecraft.client.gui.components.Checkbox.builder(message, net.minecraft.client.Minecraft.getInstance().font)
                .pos(x, y).maxWidth(width).selected(selected).build();
    }

    /** The GuiGraphics a reshaped mixin handler was given, for 1.20.1 calls in it that only pass its pose stack on */
    private static final ThreadLocal<net.minecraft.client.gui.GuiGraphics> GRAPHICS = new ThreadLocal<>();

    /** A 1.20.1 handler argument that was the pose stack: the graphics' own, remembering the graphics */
    public static com.mojang.blaze3d.vertex.PoseStack poseOf(net.minecraft.client.gui.GuiGraphics graphics) {
        GRAPHICS.set(graphics);
        return graphics.pose();
    }

    /** The graphics whose pose stack this is, when a reshaped handler handed it over; else null */
    public static net.minecraft.client.gui.GuiGraphics graphicsOf(com.mojang.blaze3d.vertex.PoseStack pose) {
        net.minecraft.client.gui.GuiGraphics graphics = GRAPHICS.get();
        return graphics != null && graphics.pose() == pose ? graphics : null;
    }

    /* Forge 1.20.1 IClientItemExtensions.renderHelmetOverlay took the screen size and partial tick; 1.21.1 hands out the graphics and delta tracker */

    public static int guiWidth(net.minecraft.client.gui.GuiGraphics graphics) {
        return graphics.guiWidth();
    }

    public static int guiHeight(net.minecraft.client.gui.GuiGraphics graphics) {
        return graphics.guiHeight();
    }

    /** The partial tick NeoForge itself passes to the 1.20.1 shaped helmet overlay */
    public static float helmetPartialTick(net.minecraft.client.DeltaTracker delta) {
        return delta.getGameTimeDeltaPartialTick(true);
    }
}
