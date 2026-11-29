package neotinkers.legacy.forge.client.gui.overlay;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Forge's {@code ForgeGui}, the HUD passed to every {@link IGuiOverlay}. NeoForge's own {@link Gui} has the same
 * {@code leftHeight}/{@code rightHeight} bookkeeping, so the runtime copies those two values in before an addon
 * overlay renders and back out afterwards ({@link #render}); the rest delegates to the game's GUI.
 */
public final class ForgeGui {
    private static ForgeGui instance;

    public int leftHeight;
    public int rightHeight;

    private ForgeGui() {
    }

    public static ForgeGui get() {
        if (instance == null) {
            instance = new ForgeGui();
        }
        return instance;
    }

    public Minecraft getMinecraft() {
        return Minecraft.getInstance();
    }

    public Font getFont() {
        return Minecraft.getInstance().font;
    }

    /** The game's HUD. */
    public Gui getGui() {
        return Minecraft.getInstance().gui;
    }

    public void setupOverlayRenderState(boolean blend, boolean depthTest) {
        if (blend) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        } else {
            RenderSystem.disableBlend();
        }
        if (depthTest) {
            RenderSystem.enableDepthTest();
        } else {
            RenderSystem.disableDepthTest();
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void sync() {
        Gui gui = getGui();
        leftHeight = gui.leftHeight;
        rightHeight = gui.rightHeight;
    }

    private void writeBack() {
        Gui gui = getGui();
        gui.leftHeight = leftHeight;
        gui.rightHeight = rightHeight;
    }

    /** Renders an addon overlay with the HUD heights shared with the game's GUI. */
    public void render(IGuiOverlay overlay, GuiGraphics graphics, float partialTick) {
        sync();
        overlay.render(this, graphics, partialTick, graphics.guiWidth(), graphics.guiHeight());
        writeBack();
    }

    /** Forge's check whether the survival HUD (hearts, food, armor) is drawn. */
    public boolean shouldDrawSurvivalElements() {
        Minecraft mc = Minecraft.getInstance();
        return mc.gameMode != null && mc.gameMode.canHurtPlayer() && mc.getCameraEntity() instanceof net.minecraft.world.entity.player.Player;
    }

    public int getGuiTicks() {
        return Minecraft.getInstance().gui.getGuiTicks();
    }
}
