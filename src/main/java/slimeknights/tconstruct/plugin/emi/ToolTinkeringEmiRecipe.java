package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.widget.TextWidget.Alignment;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.resources.ResourceLocation;
import slimeknights.tconstruct.library.recipe.tinkerstation.IDisplayToolTinkering;

import javax.annotation.Nullable;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * EMI recipe for tool tinkering at the tinker station (repairing, swapping materials and alike), same as
 * {@link slimeknights.tconstruct.plugin.jei.modifiers.ToolTinkeringCategory}.
 */
public class ToolTinkeringEmiRecipe extends AbstractTinkerStationEmiRecipe<IDisplayToolTinkering> {
  /**
   * Creates the EMI recipes for a tool tinkering recipe. Recipes that link inputs to the result, such as part swapping,
   * become one recipe per result, so looking up a part shows only the swap for that part like JEI does when focused on it.
   */
  public static List<ToolTinkeringEmiRecipe> create(ResourceLocation id, IDisplayToolTinkering recipe) {
    if (!recipe.isSlotsDynamic()) {
      List<TinkerStationLayout> variants = TinkerStationLayout.of(recipe, 5).splitLinked(recipe.linkToOutput());
      int size = variants.size();
      if (size > 1) {
        List<ToolTinkeringEmiRecipe> recipes = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
          recipes.add(new ToolTinkeringEmiRecipe(TConstructEmiHelper.variantId("tool_tinkering", id, i, size), recipe, variants.get(i)));
        }
        return recipes;
      }
    }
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
