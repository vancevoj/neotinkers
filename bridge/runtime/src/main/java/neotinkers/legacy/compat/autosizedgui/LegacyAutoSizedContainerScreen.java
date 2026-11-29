/*
 * The AutoSizedGUI 1.0.9 (1.20.1) container screen API on top of AutoSizedGUI 1.0.6c (1.21.1), both by Qikahome under the
 * MIT license (https://github.com/Qikahome/AutoSizedGUI). The 1.21.1 library JSON More bundles is older than the one 1.20.1
 * addons were built against (Qikas TconLib in Tinkers' Useful Items); this adds the 1.0.9 overridable steps.
 */
package neotinkers.legacy.compat.autosizedgui;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import qikahome.autosizedgui.AutoSizedGUI;
import qikahome.autosizedgui.api.ILayoutElement;
import qikahome.autosizedgui.screen.AutoSizedContainerScreen;
import qikahome.autosizedgui.screen.element.ItemSlot;
import qikahome.autosizedgui.screen.element.PlayerInventory;
import qikahome.autosizedgui.screen.element.TitleBar;
import qikahome.autosizedgui.widget.NinePatchRenderer;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.9's AutoSizedContainerScreen: slots are wrapped through the overridable {@link #getSlotWrapper} (1.0.6c always makes a
 * plain ItemSlot, dropping the menu's own slot rules), and the panel is filled in four overridable steps.
 */
public class LegacyAutoSizedContainerScreen<T extends AbstractContainerMenu> extends AutoSizedContainerScreen<T> {
    /** the menu's slots before 1.0.6c's constructor replaced them, handed from the constructor argument to the body */
    private static final ThreadLocal<List<Slot>> ORIGINAL_SLOTS = new ThreadLocal<>();

    public LegacyAutoSizedContainerScreen(T menu, Inventory inventory, Component title) {
        this(menu, inventory, title, menu.slots.size() - 36);
    }

    public LegacyAutoSizedContainerScreen(T menu, Inventory inventory, Component title, int containerSize) {
        super(remember(menu), inventory, title, containerSize);
        List<Slot> original = ORIGINAL_SLOTS.get();
        ORIGINAL_SLOTS.remove();
        for (int i = 0; i < menu.slots.size() && original != null && i < original.size(); i++) {
            menu.slots.set(i, getSlotWrapper(original.get(i)));
        }
    }

    private static <M extends AbstractContainerMenu> M remember(M menu) {
        ORIGINAL_SLOTS.set(new ArrayList<>(menu.slots));
        return menu;
    }

    @SuppressWarnings("unchecked")
    protected <S extends Slot & ILayoutElement> S getSlotWrapper(Slot slot) {
        return (S) ItemSlot.of(slot);
    }

    @Override
    protected void init() {
        super.init();
        // 1.0.9 sized the screen one pixel smaller than the panel in both directions
        this.imageWidth--;
        this.imageHeight--;
    }

    @Override
    protected void populatePanel() {
        addBackground();
        addTitle();
        addContainerSlots();
        addPlayerInventory();
    }

    protected void addBackground() {
        this.panel.setBackground(new NinePatchRenderer(AutoSizedGUI.BUILT_IN_GUI_TEXTURE, 0, 0, 15, 15, 256, 128, 7, 7, 7, 7));
    }

    protected void addTitle() {
        this.panel.addElement(new TitleBar(this.title));
    }

    protected void addContainerSlots() {
        for (int i = 0; i < this.containerSize; i++) {
            this.panel.addElement((ILayoutElement) this.menu.slots.get(i));
        }
    }

    protected void addPlayerInventory() {
        List<ItemSlot> slots = new ArrayList<>();
        for (int i = this.containerSize; i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.slots.get(i);
            slots.add(slot instanceof ItemSlot item ? item : ItemSlot.of(slot));
        }
        this.panel.addElement(new PlayerInventory(this.playerInventoryTitle, slots));
    }
}
