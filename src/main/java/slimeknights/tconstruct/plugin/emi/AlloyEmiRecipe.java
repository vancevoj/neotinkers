package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.widget.TextWidget.Alignment;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.mantle.fluid.tooltip.FluidTooltipHandler;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.recipe.alloying.AlloyRecipe;
import slimeknights.tconstruct.library.recipe.alloying.AlloyRecipe.AlloyIngredient;
import slimeknights.tconstruct.library.recipe.fuel.MeltingFuel;
import slimeknights.tconstruct.library.recipe.fuel.MeltingFuelLookup;

import java.awt.Color;
import java.util.List;

/**
 * EMI recipe for alloying, same as {@link slimeknights.tconstruct.plugin.jei.AlloyRecipeCategory}.
 */
public class AlloyEmiRecipe extends BasicEmiRecipe {
  private static final ResourceLocation BACKGROUND_LOC = TConstruct.getResource("textures/gui/jei/alloy.png");
  private static final Component CATALYST = TConstruct.makeTranslation("jei", "alloy.catalyst").withStyle(ChatFormatting.ITALIC);
  private static final String KEY_TEMPERATURE = TConstruct.makeTranslationKey("jei", "temperature");

  private final AlloyRecipe recipe;
  private final List<FluidStack> fuels;
  private final int maxAmount;

  public AlloyEmiRecipe(ResourceLocation id, AlloyRecipe recipe) {
    super(TConstructEmiCategories.ALLOY, id, 172, 62);
    this.recipe = recipe;
    FluidStack output = recipe.getOutput();
    int max = output.getAmount();
    for (AlloyIngredient ingredient : recipe.getInputs()) {
      List<FluidStack> fluids = ingredient.fluid().getFluids();
      for (FluidStack fluid : fluids) {
        max = Math.max(max, fluid.getAmount());
      }
      (ingredient.catalyst() ? this.catalysts : this.inputs).add(TConstructEmiHelper.fluidIngredient(fluids));
    }
    this.maxAmount = Math.max(1, max);
    if (!output.isEmpty()) {
      this.outputs.add(TConstructEmiHelper.fluid(output));
    }
    this.fuels = EmiFuels.getUsableFuels(recipe.getTemperature());
    if (!fuels.isEmpty()) {
      this.catalysts.add(TConstructEmiHelper.fluidIngredient(fuels));
    }
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    widgets.addTexture(BACKGROUND_LOC, 0, 0, 172, 62, 0, 0);

    // inputs side by side in 48 pixels, scaled against the largest amount
    List<AlloyIngredient> ingredients = recipe.getInputs();
    int count = ingredients.size();
    if (count > 0) {
      int width = 48 / count;
      for (int i = 0; i < count; i++) {
        AlloyIngredient ingredient = ingredients.get(i);
        List<FluidStack> fluids = ingredient.fluid().getFluids();
        int slotWidth = i == count - 1 ? 48 - width * (count - 1) : width;
        boolean catalyst = ingredient.catalyst();
        widgets.add(TConstructEmiHelper.tank(fluids, 19 + i * width, 11, slotWidth, 32, maxAmount, (fluid, list) -> {
          if (catalyst) {
            list.add(CATALYST);
          }
          FluidTooltipHandler.appendMaterial(fluid, list);
        })).drawBack(false).catalyst(catalyst);
      }
    }

    widgets.addAnimatedTexture(BACKGROUND_LOC, 90, 21, 24, 17, 172, 0, 200 * 50, true, false, false);
    widgets.addText(Component.translatable(KEY_TEMPERATURE, recipe.getTemperature()), 102, 5, Color.GRAY.getRGB(), false).horizontalAlign(Alignment.CENTER);

    // output
    FluidStack output = recipe.getOutput();
    widgets.add(TConstructEmiHelper.tank(List.of(output), 137, 11, 16, 32, maxAmount, FluidTooltipHandler::appendMaterial))
           .drawBack(false).recipeContext(this);

    // fuel
    if (!fuels.isEmpty()) {
      widgets.add(TConstructEmiHelper.tank(fuels, 94, 43, 16, 16, 1, (fluid, list) -> {
        MeltingFuel fuel = MeltingFuelLookup.findFuel(fluid.getFluid());
        if (fuel != null) {
          list.add(Component.translatable(KEY_TEMPERATURE, fuel.getTemperature()).withStyle(ChatFormatting.GRAY));
        }
      })).drawBack(false).catalyst(true);
      widgets.addTexture(BACKGROUND_LOC, 94, 43, 16, 16, 172, 17);
    }
  }
}
