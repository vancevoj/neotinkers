// Compile only stub of the AutoSizedGUI 1.21.1 (1.0.6c, Qikahome, MIT) API the bridge builds on; never packaged, the real library ships in JSON More.
package qikahome.autosizedgui.screen.element;

public class ItemSlot extends net.minecraft.world.inventory.Slot implements qikahome.autosizedgui.api.ILayoutElement {
    public ItemSlot(net.minecraft.world.Container container, int containerSlot, int index) {
        super(container, containerSlot, 0, 0);
        throw new AssertionError();
    }

    public static ItemSlot of(net.minecraft.world.inventory.Slot slot) {
        throw new AssertionError();
    }
}
