package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import net.minecraft.world.inventory.Slot;
import slimeknights.tconstruct.tools.menu.ReadOnlySlot;
import slimeknights.tconstruct.tools.menu.ToolContainerMenu;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * EMI "+" recipe transfer for crafting in a tool inventory (the crafting table modifier), the EMI version of
 * {@link slimeknights.tconstruct.plugin.jei.transfer.ToolInventoryTransferInfo}. A 3x3 grid works like the crafting
 * table, a 2x2 grid like the player inventory.
 */
public class ToolInventoryRecipeHandler implements StandardRecipeHandler<ToolContainerMenu> {
  /** Size of the crafting grid, 0 if none */
  private static int gridSize(ToolContainerMenu handler) {
    return Math.max(0, handler.getToolInventoryStart() - 1);
  }

  @Override
  public List<Slot> getInputSources(ToolContainerMenu handler) {
    List<Slot> slots = new ArrayList<>();
    int grid = gridSize(handler);
    for (int i = 1; i <= grid; i++) {
      slots.add(handler.getSlot(i));
    }
    // tool inventory and player inventory, skipping the slot holding the tool
    for (int i = handler.getToolInventoryStart(); i < handler.slots.size(); i++) {
      Slot slot = handler.getSlot(i);
      if (!(slot instanceof ReadOnlySlot)) {
        slots.add(slot);
      }
    }
    return slots;
  }

  @Override
  public List<Slot> getCraftingSlots(ToolContainerMenu handler) {
    List<Slot> slots = new ArrayList<>();
    int grid = gridSize(handler);
    for (int i = 1; i <= grid; i++) {
      slots.add(handler.getSlot(i));
    }
    return slots;
  }

  @Override
  public List<Slot> getCraftingSlots(EmiRecipe recipe, ToolContainerMenu handler) {
    if (gridSize(handler) != 4) {
      return getCraftingSlots(handler);
    }
    // shapeless fills the 2x2 in order, shaped maps the 3x3 inputs onto the 2x2, like EMI's player inventory handler
    if (recipe instanceof EmiCraftingRecipe crafting && crafting.shapeless) {
      return getCraftingSlots(handler);
    }
    Slot[] slots = new Slot[9];
    slots[0] = handler.getSlot(1);
    slots[1] = handler.getSlot(2);
    slots[3] = handler.getSlot(3);
    slots[4] = handler.getSlot(4);
    return Arrays.asList(slots);
  }

  @Nullable
  @Override
  public Slot getOutputSlot(ToolContainerMenu handler) {
    return gridSize(handler) > 0 ? handler.getSlot(0) : null;
  }

  @Override
  public boolean supportsRecipe(EmiRecipe recipe) {
    return recipe.getCategory() == VanillaEmiRecipeCategories.CRAFTING && recipe.supportsRecipeTree();
  }

  @Override
  public boolean canCraft(EmiRecipe recipe, EmiCraftContext<ToolContainerMenu> context) {
    int grid = gridSize(context.getScreenHandler());
    if (grid == 0) {
      return false;
    }
    if (grid == 4 && recipe instanceof EmiCraftingRecipe crafting && !crafting.canFit(2, 2)) {
      return false;
    }
    return StandardRecipeHandler.super.canCraft(recipe, context);
  }
}
