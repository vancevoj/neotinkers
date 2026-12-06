package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.widget.TextWidget.Alignment;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.resources.ResourceLocation;
import slimeknights.tconstruct.library.recipe.tinkerstation.IDisplayToolTinkering;

import java.awt.Color;
import java.util.List;

/**
 * EMI recipe for tool tinkering at the tinker station (repairing, swapping materials and alike), same as
 * {@link slimeknights.tconstruct.plugin.jei.modifiers.ToolTinkeringCategory}.
 */
public class ToolTinkeringEmiRecipe extends AbstractTinkerStationEmiRecipe<IDisplayToolTinkering> {
  public ToolTinkeringEmiRecipe(ResourceLocation id, IDisplayToolTinkering recipe) {
    super(TConstructEmiCategories.TOOL_TINKERING, id, recipe, recipe.isToolCatalyst());
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    super.addWidgets(widgets);
    // title across the top, with its explanation as a tooltip
    widgets.addText(recipe.getTitle(), 65, 3, Color.WHITE.getRGB(), true).horizontalAlign(Alignment.CENTER);
    widgets.addTooltipText(List.of(recipe.getTooltip()), 3, 3, 124, 10);
  }
}
