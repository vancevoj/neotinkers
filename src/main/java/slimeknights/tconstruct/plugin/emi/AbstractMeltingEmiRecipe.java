package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.widget.TextWidget.Alignment;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.mantle.fluid.tooltip.FluidTooltipHandler;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.recipe.fuel.MeltingFuel;
import slimeknights.tconstruct.library.recipe.fuel.MeltingFuelLookup;
import slimeknights.tconstruct.library.recipe.melting.IDisplayableMeltingRecipe;

import java.awt.Color;
import java.util.List;

/** Shared logic between melting and foundry, same as {@link slimeknights.tconstruct.plugin.jei.melting.AbstractMeltingCategory} */
public abstract class AbstractMeltingEmiRecipe extends BasicEmiRecipe {
  public static final ResourceLocation BACKGROUND_LOC = TConstruct.getResource("textures/gui/jei/melting.png");
  protected static final String KEY_COOLING_TIME = TConstruct.makeTranslationKey("jei", "melting.time");
  protected static final String KEY_TEMPERATURE = TConstruct.makeTranslationKey("jei", "temperature");
  protected static final String KEY_MULTIPLIER = TConstruct.makeTranslationKey("jei", "melting.multiplier");
  protected static final Component TOOLTIP_ORE = Component.translatable(TConstruct.makeTranslationKey("jei", "melting.ore"));

  protected final IDisplayableMeltingRecipe recipe;
  protected final List<ItemStack> inputList;
  protected final List<FluidStack> fuels;

  protected AbstractMeltingEmiRecipe(EmiRecipeCategory category, ResourceLocation id, IDisplayableMeltingRecipe recipe, List<ItemStack> inputs) {
    super(category, id, 132, 40);
    this.recipe = recipe;
    this.inputList = inputs;
    this.fuels = EmiFuels.getUsableFuels(recipe.getTemperature());
    this.inputs.add(TConstructEmiHelper.itemIngredient(inputList));
    if (!fuels.isEmpty()) {
      this.catalysts.add(TConstructEmiHelper.fluidIngredient(fuels));
    }
  }

  /** Adds the fuel temperature and rate to a fuel tooltip */
  public static void fuelTooltip(FluidStack fluid, List<Component> tooltip) {
    MeltingFuel fuel = MeltingFuelLookup.findFuel(fluid.getFluid());
    if (fuel != null) {
      tooltip.add(Component.translatable(KEY_TEMPERATURE, fuel.getTemperature()).withStyle(ChatFormatting.GRAY));
      tooltip.add(Component.translatable(KEY_MULTIPLIER, fuel.getRate() / 10f).withStyle(ChatFormatting.GRAY));
    }
  }

  /** Adds the fluid amount in Tinkers' units, used for outputs without ore boosts */
  public static void unitTooltip(FluidStack fluid, List<Component> tooltip) {
    if (FluidTooltipHandler.appendMaterialNoShift(fluid.getFluid(), fluid.getAmount(), tooltip)) {
      FluidTooltipHandler.appendShift(tooltip);
    }
  }

  /** Gets the main output fluid currently displayed, for dynamic time and temperature */
  protected abstract FluidStack displayedFluid();

  /** Adds the background, arrow, temperature and ore indicator */
  protected void addCommonWidgets(WidgetHolder widgets) {
    widgets.addTexture(BACKGROUND_LOC, 0, 0, 132, 40, 0, 0);

    // arrow fills over the melting time, with the time as a tooltip
    int time = recipe.getTime();
    widgets.addFillingArrow(56, 18, Math.max(1, time * 4) * 50);
    if (recipe.isTimeDynamic()) {
      widgets.addTooltip((mouseX, mouseY) -> TConstructEmiHelper.lines(List.of(Component.translatable(KEY_COOLING_TIME, recipe.getTime(displayedFluid()) / 4))), 56, 18, 24, 17);
    } else {
      widgets.addTooltipText(List.of(Component.translatable(KEY_COOLING_TIME, time / 5)), 56, 18, 24, 17);
    }

    // ore indicator
    if (recipe.getOreType() != null) {
      widgets.addTexture(BACKGROUND_LOC, 85, 28, 8, 8, 132, 32);
      widgets.addTooltipText(List.of(TOOLTIP_ORE), 83, 26, 12, 12);
    }

    // temperature, centered over the recipe
    if (recipe.isTemperatureDynamic()) {
      Font font = Minecraft.getInstance().font;
      widgets.addDrawable(0, 3, 113, 9, (graphics, mouseX, mouseY, delta) -> {
        Component temperature = Component.translatable(KEY_TEMPERATURE, recipe.getTemperature(displayedFluid()));
        graphics.drawString(font, temperature, (113 - font.width(temperature)) / 2, 0, Color.GRAY.getRGB(), false);
      });
    } else {
      widgets.addText(Component.translatable(KEY_TEMPERATURE, recipe.getTemperature()), 56, 3, Color.GRAY.getRGB(), false).horizontalAlign(Alignment.CENTER);
    }
  }
}
