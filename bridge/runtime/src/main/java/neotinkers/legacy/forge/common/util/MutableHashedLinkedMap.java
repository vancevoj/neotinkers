package neotinkers.legacy.forge.common.util;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/**
 * Forge's creative tab entry map ({@code BuildCreativeModeTabContentsEvent.getEntries()}) over NeoForge's event, which
 * offers the same operations as methods. Duplicates of a stack are skipped, as Forge's map did.
 */
public final class MutableHashedLinkedMap {
    private final BuildCreativeModeTabContentsEvent event;

    private MutableHashedLinkedMap(BuildCreativeModeTabContentsEvent event) {
        this.event = event;
    }

    public static MutableHashedLinkedMap of(BuildCreativeModeTabContentsEvent event) {
        return new MutableHashedLinkedMap(event);
    }

    private static CreativeModeTab.TabVisibility vis(Object value) {
        return value instanceof CreativeModeTab.TabVisibility v ? v : CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS;
    }

    private boolean has(ItemStack stack) {
        return event.getParentEntries().contains(stack) || event.getSearchEntries().contains(stack);
    }

    public Object put(Object key, Object value) {
        ItemStack stack = (ItemStack) key;
        if (!has(stack)) {
            event.accept(stack, vis(value));
        }
        return null;
    }

    public Object putFirst(Object key, Object value) {
        ItemStack stack = (ItemStack) key;
        if (!has(stack)) {
            event.insertFirst(stack, vis(value));
        }
        return null;
    }

    public Object putAfter(Object after, Object key, Object value) {
        ItemStack stack = (ItemStack) key;
        if (has(stack)) {
            return null;
        }
        if (has((ItemStack) after)) {
            event.insertAfter((ItemStack) after, stack, vis(value));
        } else {
            event.accept(stack, vis(value));
        }
        return null;
    }

    public Object putBefore(Object before, Object key, Object value) {
        ItemStack stack = (ItemStack) key;
        if (has(stack)) {
            return null;
        }
        if (has((ItemStack) before)) {
            event.insertBefore((ItemStack) before, stack, vis(value));
        } else {
            event.accept(stack, vis(value));
        }
        return null;
    }

    public Object remove(Object key) {
        event.remove((ItemStack) key, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        return null;
    }

    public boolean contains(Object key) {
        return has((ItemStack) key);
    }
}
