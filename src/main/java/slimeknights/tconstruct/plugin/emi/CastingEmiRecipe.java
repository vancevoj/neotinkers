package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.mantle.fluid.tooltip.FluidTooltipHandler;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.recipe.FluidValues;
import slimeknights.tconstruct.library.recipe.casting.IDisplayableCastingRecipe;
import slimeknights.tconstruct.plugin.emi.TConstructEmiHelper.SimpleSlot;

import java.util.ArrayList;
import java.util.List;

/**
 * EMI recipe for the casting basin and casting table categories, same layout and behavior as
 * {@link slimeknights.tconstruct.plugin.jei.casting.AbstractCastingCategory}.
 */
public class CastingEmiRecipe extends BasicEmiRecipe {
  private static final ResourceLocation BACKGROUND_LOC = TConstruct.getResource("textures/gui/jei/casting.png");
  private static final String KEY_COOLING_TIME = TConstruct.makeTranslationKey("jei", "casting.time");
  private static final Component CAST_KEPT = TConstruct.makeTranslation("jei", "casting.cast_kept");
  private static final Component CAST_CONSUMED = TConstruct.makeTranslation("jei", "casting.cast_consumed");
  /** Largest number of combinations made into recipes for a recipe whose output depends on the cast and fluid */
  private static final int MAX_DYNAMIC = 512;

  private final IDisplayableCastingRecipe recipe;
  private final boolean basin;
  private final boolean hasCast;
  /** Displayed lists, cycling together when they have the same size */
  private final List<ItemStack> castList, outputList;
  private final List<FluidStack> fluidList;

  /**
   * Creates the EMI recipes for a casting recipe. A recipe that lists the same cast for many materials becomes one recipe
   * per material, so looking up a part shows just its recipe without cycling, like JEI does when focused on it.
   */
  public static List<CastingEmiRecipe> create(EmiRecipeCategory category, ResourceLocation id, IDisplayableCastingRecipe recipe, boolean basin) {
    boolean hasCast = recipe.hasCast();
    List<ItemStack> casts = hasCast ? recipe.getCastItems() : List.of();
    List<FluidStack> fluids = recipe.getFluids();
    List<ItemStack> outputs = recipe.getOutputs();
    String prefix = category.getId().getPath();
    List<CastingEmiRecipe> recipes = new ArrayList<>();
    if (recipe.isSlotsDynamic()) {
      // the output depends on the shown cast and fluid, so compute each combination as its own recipe
      int steps = Math.min(MAX_DYNAMIC, TConstructEmiHelper.steps(casts, fluids, outputs));
      for (int i = 0; i < steps; i++) {
        SimpleSlot<ItemStack> cast = TConstructEmiHelper.itemSlot(TConstructEmiHelper.step(casts, i, ItemStack.EMPTY));
        SimpleSlot<FluidStack> fluid = TConstructEmiHelper.fluidSlot(TConstructEmiHelper.step(fluids, i, FluidStack.EMPTY));
        SimpleSlot<ItemStack> output = TConstructEmiHelper.itemSlot(TConstructEmiHelper.step(outputs, i, ItemStack.EMPTY));
        recipe.onDisplayUpdate(hasCast ? cast : TConstructEmiHelper.itemSlot(ItemStack.EMPTY), fluid, output);
        recipes.add(new CastingEmiRecipe(category, TConstructEmiHelper.variantId(prefix, id, i, steps), recipe, basin,
          hasCast ? List.of(cast.get()) : List.of(), List.of(fluid.get()), List.of(output.get())));
      }
      return recipes;
    }
    int size = outputs.size();
    boolean fluidsLinked = size > 1 && recipe.linkFluidsToOutput() && fluids.size() == size;
    boolean castsLinked = size > 1 && hasCast && recipe.linkCastToOutput() && casts.size() == size;
    if (fluidsLinked || castsLinked) {
      for (int i = 0; i < size; i++) {
        recipes.add(new CastingEmiRecipe(category, TConstructEmiHelper.variantId(prefix, id, i, size), recipe, basin,
          castsLinked ? List.of(casts.get(i)) : casts, fluidsLinked ? List.of(fluids.get(i)) : fluids, List.of(outputs.get(i))));
      }
    } else {
      recipes.add(new CastingEmiRecipe(category, id, recipe, basin, casts, fluids, outputs));
    }
    return recipes;
  }

  private CastingEmiRecipe(EmiRecipeCategory category, ResourceLocation id, IDisplayableCastingRecipe recipe, boolean basin, List<ItemStack> casts, List<FluidStack> fluids, List<ItemStack> outputs) {
    super(category, id, 117, 54);
    this.recipe = recipe;
    this.basin = basin;
    this.hasCast = recipe.hasCast();
    this.castList = casts;
    this.fluidList = fluids;
    this.outputList = outputs;

    this.inputs.add(TConstructEmiHelper.fluidIngredient(fluids));
    if (hasCast) {
      EmiIngredient cast = TConstructEmiHelper.itemIngredient(casts);
      if (recipe.isConsumed()) {
        this.inputs.add(cast);
      } else {
        this.catalysts.add(cast);
      }
    }
    for (ItemStack output : outputs) {
      if (!output.isEmpty()) {
        this.outputs.add(EmiStack.of(output));
      }
    }
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    widgets.addTexture(BACKGROUND_LOC, 0, 0, 117, 54, 0, 0);

    // tank, plus the stream from the faucet. Lists of the same size cycle together, which links them like JEI
    widgets.add(TConstructEmiHelper.tank(fluidList, 3, 3, 32, 32, FluidValues.METAL_BLOCK, FluidTooltipHandler::appendMaterial)).drawBack(false);
    widgets.addTexture(BACKGROUND_LOC, 3, 3, 32, 32, 133, 0);
    widgets.add(TConstructEmiHelper.tank(fluidList, 43, 8, 6, hasCast ? 11 : 27, 1, FluidTooltipHandler::appendMaterial)).drawBack(false);

    // block under the cast
    widgets.addTexture(BACKGROUND_LOC, 38, 35, 16, 16, 117, basin ? 16 : 0);

    // cooling arrow, filling over the cooling time
    int coolingTime = recipe.getCoolingTime();
    widgets.addAnimatedTexture(BACKGROUND_LOC, 58, 18, 24, 17, 117, 32, Math.max(5, coolingTime) * 50, true, false, false);
    if (recipe.isCoolingTimeDynamic() && !fluidList.isEmpty()) {
      widgets.addTooltip((mouseX, mouseY) -> TConstructEmiHelper.lines(List.of(
        Component.translatable(KEY_COOLING_TIME, recipe.getCoolingTime(TConstructEmiHelper.current(fluidList, FluidStack.EMPTY)) / 20))), 58, 18, 24, 17);
    } else {
      widgets.addTooltipText(List.of(Component.translatable(KEY_COOLING_TIME, coolingTime / 20)), 58, 18, 24, 17);
    }

    // cast, kept or consumed
    if (hasCast) {
      boolean consumed = recipe.isConsumed();
      widgets.add(TConstructEmiHelper.slot(castList, 37, 18)).drawBack(false).catalyst(!consumed);
      widgets.addTexture(BACKGROUND_LOC, 63, 39, 13, 11, 141, consumed ? 32 : 43);
      widgets.addTooltipText(List.of(consumed ? CAST_CONSUMED : CAST_KEPT), 63, 39, 13, 11);
    }

    // output
    widgets.add(TConstructEmiHelper.slot(outputList, 92, 17)).drawBack(false).recipeContext(this);
  }
}
