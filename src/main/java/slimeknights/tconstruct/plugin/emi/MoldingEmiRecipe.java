package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.recipe.TinkerRecipeTypes;
import slimeknights.tconstruct.library.recipe.molding.MoldingRecipe;

/**
 * EMI recipe for molding casts, same as {@link slimeknights.tconstruct.plugin.jei.MoldingRecipeCategory}.
 */
public class MoldingEmiRecipe extends BasicEmiRecipe {
  private static final ResourceLocation BACKGROUND_LOC = TConstruct.getResource("textures/gui/jei/casting.png");
  private static final Component TOOLTIP_PATTERN_CONSUMED = Component.translatable(TConstruct.makeTranslationKey("jei", "molding.pattern_consumed"));

  private final boolean basin;
  private final boolean patternConsumed;
  private final EmiIngredient material, pattern;
  private final EmiStack result;

  public MoldingEmiRecipe(ResourceLocation id, MoldingRecipe recipe) {
    super(TConstructEmiCategories.MOLDING, id, 70, 57);
    this.basin = recipe.getType() == TinkerRecipeTypes.MOLDING_BASIN.get();
    this.patternConsumed = recipe.isPatternConsumed();
    this.material = EmiIngredient.of(recipe.getMaterial());
    this.inputs.add(material);
    Ingredient patternIngredient = recipe.getPattern();
    if (patternIngredient.isEmpty()) {
      this.pattern = EmiStack.EMPTY;
    } else {
      this.pattern = EmiIngredient.of(patternIngredient);
      (patternConsumed ? this.inputs : this.catalysts).add(pattern);
    }
    ItemStack output = Minecraft.getInstance().level != null ? recipe.getResultItem(Minecraft.getInstance().level.registryAccess()) : ItemStack.EMPTY;
    this.result = output.isEmpty() ? EmiStack.EMPTY : EmiStack.of(output);
    if (!result.isEmpty()) {
      this.outputs.add(result);
    }
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    widgets.addTexture(EmiTexture.EMPTY_ARROW, 24, 23);
    int blockV = basin ? 16 : 0;
    widgets.addTexture(BACKGROUND_LOC, 3, 40, 16, 16, 117, blockV);
    widgets.addSlot(material, 2, 23).drawBack(false);
    widgets.addSlot(result, 50, 23).drawBack(false).recipeContext(this);

    if (pattern.isEmpty()) {
      // no mold means the item is picked up, so no table on the output side
      widgets.addTexture(BACKGROUND_LOC, 8, 17, 6, 6, 76, 55);
    } else {
      // pressing into the table, draw the pressed item on both sides
      widgets.addTexture(BACKGROUND_LOC, 8, 17, 6, 6, 70, 55);
      widgets.addTexture(BACKGROUND_LOC, 51, 40, 16, 16, 117, blockV);
      SlotWidget patternSlot = widgets.addSlot(pattern, 2, 0).drawBack(false).catalyst(!patternConsumed);
      if (patternConsumed) {
        patternSlot.appendTooltip(TOOLTIP_PATTERN_CONSUMED);
      } else {
        widgets.addSlot(pattern, 50, 7).drawBack(false);
      }
    }
  }
}
