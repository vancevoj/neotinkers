// Compile only stub of the AutoSizedGUI 1.21.1 (1.0.6c, Qikahome, MIT) API the bridge builds on; never packaged, the real library ships in JSON More.
package qikahome.autosizedgui.screen;

public class AutoSizedContainerScreen<T extends net.minecraft.world.inventory.AbstractContainerMenu> extends net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<T> {
    protected final int containerSize = 0;
    protected final qikahome.autosizedgui.widget.AutoLayoutPanel panel = null;

    public AutoSizedContainerScreen(T menu, net.minecraft.world.entity.player.Inventory inventory, net.minecraft.network.chat.Component title) {
        super(menu, inventory, title);
        throw new AssertionError();
    }

    public AutoSizedContainerScreen(T menu, net.minecraft.world.entity.player.Inventory inventory, net.minecraft.network.chat.Component title, int containerSize) {
        super(menu, inventory, title);
        throw new AssertionError();
    }

    @Override
    protected void init() {
        throw new AssertionError();
    }

    protected void populatePanel() {
        throw new AssertionError();
    }

    @Override
    protected void renderBg(net.minecraft.client.gui.GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        throw new AssertionError();
    }
}
