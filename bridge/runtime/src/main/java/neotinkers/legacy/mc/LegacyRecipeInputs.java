package neotinkers.legacy.mc;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeInput;

import java.util.ArrayList;
import java.util.List;

/** 1.21.1 recipe inputs seen as the 1.20.1 containers addon recipe classes take. */
public final class LegacyRecipeInputs {
    private LegacyRecipeInputs() {
    }

    /** Tinkers and Mantle inputs are containers already; crafting inputs become a crafting container; the rest a read only container */
    public static Container container(RecipeInput input) {
        if (input instanceof Container c) {
            return c;
        }
        if (input instanceof CraftingInput crafting) {
            return new Crafting(crafting);
        }
        return new ReadOnly(input);
    }

    public static RegistryAccess registryAccess(HolderLookup.Provider provider) {
        return provider instanceof RegistryAccess access ? access : LegacyContext.live();
    }

    private static class ReadOnly implements Container {
        final RecipeInput input;

        ReadOnly(RecipeInput input) {
            this.input = input;
        }

        @Override
        public int getContainerSize() {
            return input.size();
        }

        @Override
        public boolean isEmpty() {
            return input.isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            return slot >= 0 && slot < input.size() ? input.getItem(slot) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
        }
    }

    private static final class Crafting extends ReadOnly implements CraftingContainer {
        private final CraftingInput crafting;

        Crafting(CraftingInput crafting) {
            super(crafting);
            this.crafting = crafting;
        }

        @Override
        public int getWidth() {
            return crafting.width();
        }

        @Override
        public int getHeight() {
            return crafting.height();
        }

        @Override
        public List<ItemStack> getItems() {
            return new ArrayList<>(crafting.items());
        }

        @Override
        public void fillStackedContents(StackedContents contents) {
            for (ItemStack stack : crafting.items()) {
                contents.accountSimpleStack(stack);
            }
        }
    }
}
