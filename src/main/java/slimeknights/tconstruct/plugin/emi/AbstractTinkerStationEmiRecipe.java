package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.TextWidget.Alignment;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.common.TinkerTags;
import slimeknights.tconstruct.library.recipe.RecipeResult;
import slimeknights.tconstruct.library.recipe.tinkerstation.IDisplayTinkerStationRecipe;
import slimeknights.tconstruct.library.tools.helper.ToolBuildHandler;
import slimeknights.tconstruct.library.tools.item.IModifiable;

import javax.annotation.Nullable;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared layout for the modifier and tool tinkering categories, same as {@link slimeknights.tconstruct.plugin.jei.modifiers.AbstractTinkerStationCategory}.
 */
public abstract class AbstractTinkerStationEmiRecipe<T extends IDisplayTinkerStationRecipe> extends BasicEmiRecipe implements TinkerStationRecipeHandler.Transferable {
  protected static final ResourceLocation BACKGROUND_LOC = TConstruct.getResource("textures/gui/jei/tinker_station.png");
  /** Item positions of the 5 input slots */
  private static final int[][] INPUT_POS = {{3, 33}, {25, 15}, {47, 33}, {43, 58}, {7, 58}};
  /** Variants of single part tools for lookup, as in JEI */
  private static final Map<IModifiable,List<ItemStack>> LOOKUP_CACHE = new ConcurrentHashMap<>();

  protected final T recipe;
  private final boolean toolCatalyst;
  /** Displayed lists, aligned so slots linked in JEI cycle together */
  private final List<List<ItemStack>> inputLists;
  private final List<ItemStack> toolWithout, toolWith;
  /** Inputs filled by the "+" button, in slot order */
  private final List<List<ItemStack>> stationInputs;

  protected AbstractTinkerStationEmiRecipe(EmiRecipeCategory category, ResourceLocation id, T recipe, boolean toolCatalyst) {
    this(category, id, recipe, toolCatalyst, null);
  }

  /**
   * @param variant  Layout of one variant of the recipe, used for both display and lookups. Null shows the whole recipe.
   */
  protected AbstractTinkerStationEmiRecipe(EmiRecipeCategory category, ResourceLocation id, T recipe, boolean toolCatalyst, @Nullable TinkerStationLayout variant) {
    super(category, id, 128, 77);
    this.recipe = recipe;
    this.toolCatalyst = toolCatalyst;

    TinkerStationLayout layout = variant != null ? variant : TinkerStationLayout.of(recipe, 5);
    this.inputLists = layout.inputs();
    this.toolWithout = layout.without();
    this.toolWith = layout.with();
    List<ItemStack> without, with;
    List<List<ItemStack>> inputs;
    if (variant != null) {
      without = variant.without();
      with = variant.with();
      inputs = variant.inputs();
    } else {
      without = recipe.getToolWithoutModifier();
      with = recipe.getToolWithModifier();
      inputs = new ArrayList<>(5);
      for (int i = 0; i < 5; i++) {
        inputs.add(recipe.getDisplayItems(i));
      }
    }
    this.stationInputs = inputs;

    // lookup lists use every entry of the recipe, or of the variant when split
    for (List<ItemStack> input : inputs) {
      if (!input.isEmpty()) {
        this.inputs.add(TConstructEmiHelper.itemIngredient(input));
      }
    }
    List<ItemStack> toolLookup = new ArrayList<>(without);
    // hack from JEI: single part tools also list their material variants for lookup
    for (ItemStack stack : without) {
      if (stack.is(TinkerTags.Items.SINGLEPART_TOOL) && stack.getItem() instanceof IModifiable modifiable) {
        toolLookup.addAll(LOOKUP_CACHE.computeIfAbsent(modifiable, item -> {
          List<ItemStack> variants = new ArrayList<>();
          ToolBuildHandler.addVariants(variants::add, item, "");
          return variants;
        }));
      }
    }
    if (!toolLookup.isEmpty()) {
      (toolCatalyst ? this.catalysts : this.inputs).add(TConstructEmiHelper.itemIngredient(toolLookup));
    }
    if (!toolCatalyst) {
      for (ItemStack stack : with) {
        if (!stack.isEmpty()) {
          this.outputs.add(EmiStack.of(stack));
        }
      }
    }
  }

  @Override
  public List<EmiIngredient> getStationInputs() {
    // the 5 inputs in order, as the JEI transfer fills them
    List<EmiIngredient> inputs = new ArrayList<>(5);
    for (List<ItemStack> stacks : stationInputs) {
      inputs.add(stacks.isEmpty() ? EmiStack.EMPTY : TConstructEmiHelper.itemIngredient(stacks));
    }
    return inputs;
  }

  /** Clears the single part tool cache on reload */
  static void clearLookupCache() {
    LOOKUP_CACHE.clear();
  }

  /** Text shown above the inputs, or null for none */
  @Nullable
  protected Component getVariantText() {
    return recipe.getVariant();
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    // the background includes the slot frames and arrow
    widgets.addTexture(BACKGROUND_LOC, 0, 0, 128, 77, 0, 0);

    // inputs, showing the slot icon when empty
    for (int i = 0; i < 5; i++) {
      List<ItemStack> stacks = inputLists.get(i);
      int x = INPUT_POS[i][0];
      int y = INPUT_POS[i][1];
      if (stacks.isEmpty()) {
        widgets.addTexture(BACKGROUND_LOC, x, y, 16, 16, 128 + (i + 1) * 16, 0);
      } else {
        widgets.add(TConstructEmiHelper.slot(stacks, x - 1, y - 1)).drawBack(false);
      }
    }

    // tools
    widgets.add(TConstructEmiHelper.slot(toolWithout, 24, 37)).drawBack(false).catalyst(toolCatalyst);
    widgets.add(TConstructEmiHelper.slot(toolWith, 104, 33)).drawBack(false).recipeContext(this);

    // no result means the recipe cannot apply to the tool, show why
    if (toolWith.isEmpty() && !toolWithout.isEmpty()) {
      widgets.addTexture(BACKGROUND_LOC, 71, 33, 22, 17, 144, 33);
      RecipeResult<ItemStack> result = recipe.onFocused(toolWithout.get(0));
      if (result.hasError()) {
        widgets.addTooltipText(List.of(result.getMessage()), 71, 33, 22, 17);
      }
    }

    Component variant = getVariantText();
    if (variant != null) {
      widgets.addText(variant, 85, 16, Color.GRAY.getRGB(), false).horizontalAlign(Alignment.CENTER);
    }
  }
}
