package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.tconstruct.library.recipe.FluidValues;
import slimeknights.tconstruct.library.recipe.melting.IDisplayableMeltingRecipe;

import java.util.ArrayList;
import java.util.List;

/**
 * EMI recipe for the foundry category, same as {@link slimeknights.tconstruct.plugin.jei.melting.FoundryCategory}:
 * melting with byproducts side by side in the output tank, liquid fuels only.
 */
public class FoundryEmiRecipe extends AbstractMeltingEmiRecipe {
  private final List<List<FluidStack>> outputLists;

  /**
   * Creates the EMI recipes for a foundry recipe, one per material when the recipe lists the same melting for many
   * materials, like {@link MeltingEmiRecipe#create(EmiRecipeCategory, ResourceLocation, IDisplayableMeltingRecipe)}.
   */
  public static List<FoundryEmiRecipe> create(EmiRecipeCategory category, ResourceLocation id, IDisplayableMeltingRecipe recipe) {
    List<ItemStack> inputs = recipe.getInputs();
    List<List<FluidStack>> outputs = recipe.getOutputWithByproducts();
    int size = outputs.isEmpty() ? 0 : outputs.get(0).size();
    if (size > 1 && inputs.size() == size) {
      List<FoundryEmiRecipe> recipes = new ArrayList<>(size);
      for (int i = 0; i < size; i++) {
        int index = i;
        // byproducts listed per material follow the material, others stay as they are
        List<List<FluidStack>> variant = outputs.stream().map(list -> list.size() == size ? List.of(list.get(index)) : list).toList();
        recipes.add(new FoundryEmiRecipe(category, TConstructEmiHelper.variantId(category.getId().getPath(), id, i, size), recipe, List.of(inputs.get(i)), variant));
      }
      return recipes;
    }
    return List.of(new FoundryEmiRecipe(category, id, recipe, inputs, outputs));
  }

  private FoundryEmiRecipe(EmiRecipeCategory category, ResourceLocation id, IDisplayableMeltingRecipe recipe, List<ItemStack> inputs, List<List<FluidStack>> outputs) {
    super(category, id, recipe, inputs);
    this.outputLists = outputs;
    for (List<FluidStack> list : outputLists) {
      for (FluidStack output : list) {
        if (!output.isEmpty()) {
          this.outputs.add(TConstructEmiHelper.fluid(output));
        }
      }
    }
  }

  @Override
  protected FluidStack displayedFluid() {
    return outputLists.isEmpty() ? FluidStack.EMPTY : TConstructEmiHelper.current(outputLists.get(0), FluidStack.EMPTY);
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    addCommonWidgets(widgets);

    // input, cycling with the outputs when the sizes match
    widgets.add(TConstructEmiHelper.slot(inputList, 23, 17)).drawBack(false);

    // outputs side by side, scaled against the largest amount like CategoryUtil.drawMultipleFluids
    int count = outputLists.size();
    if (count > 0) {
      int maxAmount = FluidValues.METAL_BLOCK;
      for (List<FluidStack> list : outputLists) {
        for (FluidStack fluid : list) {
          maxAmount = Math.max(maxAmount, fluid.getAmount());
        }
      }
      int width = 32 / count;
      for (int i = 0; i < count; i++) {
        List<FluidStack> fluids = outputLists.get(i);
        int slotWidth = i == count - 1 ? 32 - width * (count - 1) : width;
        widgets.add(TConstructEmiHelper.tank(fluids, 96 + i * width, 4, slotWidth, 32, maxAmount, AbstractMeltingEmiRecipe::unitTooltip))
               .drawBack(false).recipeContext(this);
      }
    }

    // liquid fuel
    if (!fuels.isEmpty()) {
      widgets.add(TConstructEmiHelper.tank(fuels, 4, 4, 12, 32, 1, AbstractMeltingEmiRecipe::fuelTooltip))
             .drawBack(false).catalyst(true);
    }
  }
}
