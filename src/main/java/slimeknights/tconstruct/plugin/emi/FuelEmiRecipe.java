package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.recipe.fuel.MeltingFuel;

import java.awt.Color;
import java.util.List;

/**
 * EMI recipe for melting fuels, same as {@link slimeknights.tconstruct.plugin.jei.melting.FuelCategory}:
 * temperature, speed and how long the fuel lasts.
 */
public class FuelEmiRecipe extends BasicEmiRecipe {
  private static final Component SOLID = TConstruct.makeTranslation("jei", "fuel.solid");
  private static final Component LASTS = TConstruct.makeTranslation("jei", "fuel.duration.lasts");
  private static final String KEY_LIQUID_DURATION = TConstruct.makeTranslationKey("jei", "fuel.duration.liquid");
  private static final String KEY_SOLID_DURATION = TConstruct.makeTranslationKey("jei", "fuel.duration.solid");

  private final MeltingFuel fuel;
  private final List<FluidStack> fluids;
  private final List<ItemStack> solidFuels;

  public FuelEmiRecipe(ResourceLocation id, MeltingFuel fuel) {
    super(TConstructEmiCategories.FUEL, id, 132, 40);
    this.fuel = fuel;
    this.fluids = fuel.getInputs();
    if (fluids.isEmpty()) {
      // no fluids means this is the solid fuel info, every burnable item is an input for lookup
      this.solidFuels = EmiFuels.SOLID_FUELS.get();
      this.inputs.add(TConstructEmiHelper.itemIngredient(EmiFuels.getAllSolidFuels()));
    } else {
      this.solidFuels = List.of();
      this.inputs.add(TConstructEmiHelper.fluidIngredient(fluids));
    }
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    Font font = Minecraft.getInstance().font;
    Component title = SOLID;
    if (!fluids.isEmpty()) {
      title = fluids.get(0).getHoverName();
      widgets.addTexture(AbstractMeltingEmiRecipe.BACKGROUND_LOC, 3, 3, 14, 34, 3, 3);
      widgets.add(TConstructEmiHelper.tank(fluids, 4, 4, 12, 32, 100, AbstractMeltingEmiRecipe::unitTooltip)).drawBack(false);
      int duration = fuel.getDuration() / 5;
      widgets.addDrawable(21, 31, 105, 9, (graphics, mouseX, mouseY, delta) -> {
        FluidStack fluid = TConstructEmiHelper.current(fluids, FluidStack.EMPTY);
        if (!fluid.isEmpty()) {
          graphics.drawString(font, LASTS, 0, 0, Color.GRAY.getRGB(), false);
          Component string = Component.translatable(KEY_LIQUID_DURATION, duration, fluid.getAmount());
          graphics.drawString(font, string, 105 - font.width(string), 0, Color.GRAY.getRGB(), false);
        }
      });
    } else {
      widgets.add(TConstructEmiHelper.slot(solidFuels, 1, 11));
      widgets.addDrawable(21, 31, 105, 9, (graphics, mouseX, mouseY, delta) -> {
        ItemStack stack = TConstructEmiHelper.current(solidFuels, ItemStack.EMPTY);
        if (!stack.isEmpty()) {
          graphics.drawString(font, LASTS, 0, 0, Color.GRAY.getRGB(), false);
          Component string = Component.translatable(KEY_SOLID_DURATION, EmiFuels.getFuelDuration(stack) / 20);
          graphics.drawString(font, string, 105 - font.width(string), 0, Color.GRAY.getRGB(), false);
        }
      });
    }
    widgets.addText(title, 21, 0, Color.WHITE.getRGB(), true);
    widgets.addText(Component.translatable(AbstractMeltingEmiRecipe.KEY_TEMPERATURE, fuel.getTemperature()), 21, 11, Color.GRAY.getRGB(), false);
    widgets.addText(Component.translatable(AbstractMeltingEmiRecipe.KEY_MULTIPLIER, fuel.getRate() / 10f), 21, 21, Color.GRAY.getRGB(), false);
  }
}
