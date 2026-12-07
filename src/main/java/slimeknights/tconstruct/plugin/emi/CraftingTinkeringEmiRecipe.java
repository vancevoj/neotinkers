package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import slimeknights.tconstruct.library.recipe.tinkerstation.IDisplayCraftingTinkering;

import java.util.ArrayList;
import java.util.List;

/**
 * Crafting table display for tool tinkering in the crafting table (such as repairing with a repair kit), same as
 * {@link slimeknights.tconstruct.plugin.jei.modifiers.ToolTinkeringExtension}: shapeless, tool first, the result
 * following the shown inputs. A shapeless EMI crafting recipe, so the "+" button fills crafting grids.
 */
public class CraftingTinkeringEmiRecipe extends EmiCraftingRecipe {
  private final IDisplayCraftingTinkering recipe;
  /** Grid contents in shapeless order, tool first */
  private final List<List<ItemStack>> grid;
  private final List<ItemStack> result;
  private final List<EmiStack> outputList;

  public CraftingTinkeringEmiRecipe(ResourceLocation id, IDisplayCraftingTinkering recipe) {
    super(inputs(recipe), EmiStack.EMPTY, id, true);
    this.recipe = recipe;
    TinkerStationLayout layout = TinkerStationLayout.of(recipe, recipe.getInputCount());
    this.grid = new ArrayList<>(layout.inputs().size() + 1);
    grid.add(layout.without());
    grid.addAll(layout.inputs());
    this.result = layout.with();

    List<EmiStack> outputList = new ArrayList<>();
    if (!recipe.isToolCatalyst()) {
      for (ItemStack stack : recipe.getToolWithModifier()) {
        if (!stack.isEmpty()) {
          outputList.add(EmiStack.of(stack));
        }
      }
    }
    this.outputList = outputList;
  }

  /** Inputs in shapeless order, tool first, every variant for lookup */
  private static List<EmiIngredient> inputs(IDisplayCraftingTinkering recipe) {
    List<EmiIngredient> inputs = new ArrayList<>();
    inputs.add(TConstructEmiHelper.itemIngredient(recipe.getToolWithoutModifier()));
    for (int i = 0; i < recipe.getInputCount(); i++) {
      List<ItemStack> stacks = recipe.getDisplayItems(i);
      if (!stacks.isEmpty()) {
        inputs.add(TConstructEmiHelper.itemIngredient(stacks));
      }
    }
    return inputs;
  }

  @Override
  public List<EmiStack> getOutputs() {
    return outputList;
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    // fill the grid like a shapeless crafting recipe
    int size = grid.size() > 4 ? 3 : grid.size() > 1 ? 2 : 1;
    for (int i = 0; i < 9; i++) {
      int x = i % 3;
      int y = i / 3;
      int index = y * size + x;
      boolean used = x < size && y < size && index < grid.size();
      widgets.add(TConstructEmiHelper.slot(used ? grid.get(index) : List.of(), x * 18, y * 18));
    }
    widgets.addTexture(EmiTexture.EMPTY_ARROW, 60, 18);
    widgets.addTexture(EmiTexture.SHAPELESS, 97, 0);
    widgets.add(TConstructEmiHelper.slot(result, 92, 14)).large(true).recipeContext(this);
    // what the recipe does, as in the JEI extension
    List<Component> information = recipe.getInformation();
    if (!information.isEmpty()) {
      widgets.addTooltipText(information, 60, 18, 24, 17);
    }
  }
}
