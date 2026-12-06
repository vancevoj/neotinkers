package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.mantle.fluid.tooltip.FluidTooltipHandler;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.common.config.Config;
import slimeknights.tconstruct.library.recipe.FluidValues;
import slimeknights.tconstruct.library.recipe.fuel.MeltingFuel;
import slimeknights.tconstruct.library.recipe.fuel.MeltingFuelLookup;
import slimeknights.tconstruct.library.recipe.melting.IDisplayableMeltingRecipe;
import slimeknights.tconstruct.library.recipe.melting.IMeltingContainer.OreRateType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * EMI recipe for the melting category (melter and smeltery), same as {@link slimeknights.tconstruct.plugin.jei.melting.MeltingCategory}:
 * input item, melted fluid output, usable liquid fuels and, for low temperatures, solid fuels.
 */
public class MeltingEmiRecipe extends AbstractMeltingEmiRecipe {
  private static final Component TOOLTIP_SMELTERY = TConstruct.makeTranslation("jei", "melting.smeltery").withStyle(ChatFormatting.GRAY, ChatFormatting.UNDERLINE);
  private static final Component TOOLTIP_MELTER = TConstruct.makeTranslation("jei", "melting.melter").withStyle(ChatFormatting.GRAY, ChatFormatting.UNDERLINE);

  private final List<FluidStack> outputList;
  private final boolean solidFuel;

  /**
   * Creates the EMI recipes for a melting recipe. A recipe listing the same melting for many materials (such as melting
   * a part of any material) becomes one recipe per material, so looking one up shows it on its own like JEI does.
   */
  public static List<MeltingEmiRecipe> create(EmiRecipeCategory category, ResourceLocation id, IDisplayableMeltingRecipe recipe) {
    List<ItemStack> inputs = recipe.getInputs();
    List<FluidStack> outputs = recipe.getOutputs();
    int size = outputs.size();
    if (size > 1 && inputs.size() == size) {
      List<MeltingEmiRecipe> recipes = new ArrayList<>(size);
      for (int i = 0; i < size; i++) {
        recipes.add(new MeltingEmiRecipe(category, TConstructEmiHelper.variantId(category.getId().getPath(), id, i, size), recipe, List.of(inputs.get(i)), List.of(outputs.get(i))));
      }
      return recipes;
    }
    return List.of(new MeltingEmiRecipe(category, id, recipe, inputs, outputs));
  }

  private MeltingEmiRecipe(EmiRecipeCategory category, ResourceLocation id, IDisplayableMeltingRecipe recipe, List<ItemStack> inputs, List<FluidStack> outputs) {
    super(category, id, recipe, inputs);
    this.outputList = outputs;
    this.solidFuel = recipe.getTemperature() <= MeltingFuelLookup.getSolid().getTemperature();
    for (FluidStack output : outputList) {
      if (!output.isEmpty()) {
        this.outputs.add(TConstructEmiHelper.fluid(output));
      }
    }
    if (solidFuel) {
      this.catalysts.add(TConstructEmiHelper.itemIngredient(EmiFuels.SOLID_FUELS.get()));
    }
  }

  @Override
  protected FluidStack displayedFluid() {
    return TConstructEmiHelper.current(outputList, FluidStack.EMPTY);
  }

  /** Tooltip for the output, showing the melter and smeltery amounts when ore boosts differ */
  private static BiConsumer<FluidStack,List<Component>> outputTooltip(@javax.annotation.Nullable OreRateType oreType) {
    if (oreType != OreRateType.METAL && oreType != OreRateType.GEM) {
      return AbstractMeltingEmiRecipe::unitTooltip;
    }
    return (stack, list) -> {
      Fluid fluid = stack.getFluid();
      int amount = stack.getAmount();
      int smelteryAmount = Config.COMMON.smelteryOreRate.applyOreBoost(oreType, amount);
      int melterAmount = Config.COMMON.melterOreRate.applyOreBoost(oreType, amount);
      boolean shift;
      if (smelteryAmount != melterAmount) {
        list.add(TOOLTIP_MELTER);
        shift = FluidTooltipHandler.appendMaterialNoShift(fluid, melterAmount, list);
        list.add(Component.empty());
        list.add(TOOLTIP_SMELTERY);
        shift = FluidTooltipHandler.appendMaterialNoShift(fluid, smelteryAmount, list) || shift;
      } else {
        shift = FluidTooltipHandler.appendMaterialNoShift(fluid, smelteryAmount, list);
      }
      if (shift) {
        FluidTooltipHandler.appendShift(list);
      }
    };
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    addCommonWidgets(widgets);

    // input, cycling with the output when the sizes match
    widgets.add(TConstructEmiHelper.slot(inputList, 23, 17)).drawBack(false);

    // output
    widgets.add(TConstructEmiHelper.tank(outputList, 96, 4, 32, 32, FluidValues.METAL_BLOCK, outputTooltip(recipe.getOreType())))
           .drawBack(false).recipeContext(this);
    widgets.addTexture(BACKGROUND_LOC, 96, 4, 32, 32, 132, 0);

    // fuels valid for this recipe
    int fuelHeight = 32;
    if (solidFuel) {
      fuelHeight = 15;
      widgets.addTexture(BACKGROUND_LOC, 1, 19, 18, 20, 164, 0);
      MeltingFuel solid = MeltingFuelLookup.getSolid();
      List<ItemStack> solidFuels = EmiFuels.SOLID_FUELS.get();
      widgets.add(TConstructEmiHelper.slot(solidFuels, 1, 21, (stack, tooltip) -> {
        tooltip.add(Component.translatable(KEY_TEMPERATURE, solid.getTemperature()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(KEY_MULTIPLIER, solid.getRate() / 10f).withStyle(ChatFormatting.GRAY));
      })).drawBack(false).catalyst(true);
    }
    if (!fuels.isEmpty()) {
      widgets.add(TConstructEmiHelper.tank(fuels, 4, 4, 12, fuelHeight, 1, AbstractMeltingEmiRecipe::fuelTooltip))
             .drawBack(false).catalyst(true);
    }
  }
}
