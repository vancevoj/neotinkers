package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.widget.TextWidget.Alignment;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.resources.ResourceLocation;
import slimeknights.tconstruct.library.recipe.tinkerstation.IDisplayToolTinkering;

import javax.annotation.Nullable;
import java.awt.Color;
import java.util.List;

/**
 * EMI recipe for tool tinkering at the tinker station (repairing, swapping materials and alike), same as
 * {@link slimeknights.tconstruct.plugin.jei.modifiers.ToolTinkeringCategory}.
 */
public class ToolTinkeringEmiRecipe extends AbstractTinkerStationEmiRecipe<IDisplayToolTinkering> {
  /**
   * Creates the EMI recipes for a tool tinkering recipe. One recipe per tinkering recipe that cycles through its
   * materials, like JEI lists it and like official Tinkers' Construct shows it in EMI through EMI's JEI support.
   * Part swapping stays in step: each part shows next to the tool it makes.
   */
  public static List<ToolTinkeringEmiRecipe> create(ResourceLocation id, IDisplayToolTinkering recipe) {
    return List.of(new ToolTinkeringEmiRecipe(id, recipe, null));
  }

  private ToolTinkeringEmiRecipe(ResourceLocation id, IDisplayToolTinkering recipe, @Nullable TinkerStationLayout variant) {
    super(TConstructEmiCategories.TOOL_TINKERING, id, recipe, recipe.isToolCatalyst(), variant);
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    super.addWidgets(widgets);
    // title across the top, with its explanation as a tooltip
    widgets.addText(recipe.getTitle(), 65, 3, Color.WHITE.getRGB(), true).horizontalAlign(Alignment.CENTER);
    widgets.addTooltipText(List.of(recipe.getTooltip()), 3, 3, 124, 10);
  }
}
