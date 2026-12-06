package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import slimeknights.tconstruct.library.recipe.modifiers.severing.SeveringRecipe;

import java.util.List;

/**
 * EMI recipe for severing, same as {@link slimeknights.tconstruct.plugin.jei.entity.SeveringCategory}.
 */
public class SeveringEmiRecipe extends BasicEmiRecipe {
  private final SeveringRecipe recipe;

  public SeveringEmiRecipe(ResourceLocation id, SeveringRecipe recipe) {
    super(TConstructEmiCategories.SEVERING, id, 100, 38);
    this.recipe = recipe;
    // spawn eggs stand in for the entities for lookup
    List<ItemStack> eggs = recipe.getIngredient().getEggs();
    if (eggs.stream().anyMatch(stack -> !stack.isEmpty())) {
      this.inputs.add(TConstructEmiHelper.itemIngredient(eggs));
    }
    ItemStack output = recipe.getOutput();
    if (!output.isEmpty()) {
      this.outputs.add(EmiStack.of(output));
    }
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    EmiEntityRenderer.add(widgets, recipe.getIngredient().getDisplay(), 3, 3, 32);
    widgets.addTexture(EmiTexture.EMPTY_ARROW, 42, 10);
    widgets.addSlot(outputs.isEmpty() ? EmiStack.EMPTY : outputs.get(0), 71, 6).large(true).recipeContext(this);
  }
}
