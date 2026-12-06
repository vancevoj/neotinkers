package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.common.TinkerTags;
import slimeknights.tconstruct.library.client.GuiUtil;
import slimeknights.tconstruct.library.client.materials.MaterialTooltipCache;
import slimeknights.tconstruct.library.materials.definition.MaterialVariant;
import slimeknights.tconstruct.library.recipe.partbuilder.IDisplayPartBuilderRecipe;
import slimeknights.tconstruct.library.recipe.partbuilder.Pattern;
import slimeknights.tconstruct.library.tools.layout.Patterns;

import java.util.ArrayList;
import java.util.List;

/**
 * EMI recipe for the part builder, same as {@link slimeknights.tconstruct.plugin.jei.partbuilder.PartBuilderCategory}.
 */
public class PartBuilderEmiRecipe extends BasicEmiRecipe {
  private static final ResourceLocation BACKGROUND_LOC = TConstruct.getResource("textures/gui/jei/tinker_station.png");
  private static final Component REUSABLE = TConstruct.makeTranslation("jei", "part_builder.reusable").withStyle(ChatFormatting.GRAY);
  private static final Component CONSUMED = TConstruct.makeTranslation("jei", "part_builder.consumed").withStyle(ChatFormatting.GRAY);
  private static final String KEY_COST = TConstruct.makeTranslationKey("jei", "part_builder.cost");

  private final IDisplayPartBuilderRecipe recipe;
  private final List<ItemStack> materialItems, patternItems, resultItems;
  private final List<Pattern> patterns;
  private final List<MaterialVariant> materials;
  private final boolean reusablePattern;

  /**
   * Creates the EMI recipes for a part builder recipe. A recipe listing the same part for many materials becomes one
   * recipe per material, so looking one up shows it on its own like JEI does when focused on it.
   */
  public static List<PartBuilderEmiRecipe> create(ResourceLocation id, IDisplayPartBuilderRecipe recipe) {
    List<ItemStack> materialItems = recipe.getMaterialItems(MaterialVariant.UNKNOWN, ItemStack.EMPTY, false);
    List<Pattern> patterns = recipe.getPatterns();
    List<MaterialVariant> materials = recipe.getMaterials(MaterialVariant.UNKNOWN, ItemStack.EMPTY, false);
    List<ItemStack> results = recipe.getResultItems(MaterialVariant.UNKNOWN, ItemStack.EMPTY, false);
    int size = results.size();
    boolean materialsLinked = size > 1 && materials.size() == size;
    boolean itemsLinked = size > 1 && materialItems.size() == size;
    boolean patternsLinked = size > 1 && patterns.size() == size;
    if (materialsLinked || itemsLinked || patternsLinked) {
      List<PartBuilderEmiRecipe> recipes = new ArrayList<>(size);
      for (int i = 0; i < size; i++) {
        recipes.add(new PartBuilderEmiRecipe(TConstructEmiHelper.variantId("part_builder", id, i, size), recipe,
          itemsLinked ? List.of(materialItems.get(i)) : materialItems, patternsLinked ? List.of(patterns.get(i)) : patterns,
          materialsLinked ? List.of(materials.get(i)) : materials, List.of(results.get(i))));
      }
      return recipes;
    }
    return List.of(new PartBuilderEmiRecipe(id, recipe, materialItems, patterns, materials, results));
  }

  private PartBuilderEmiRecipe(ResourceLocation id, IDisplayPartBuilderRecipe recipe, List<ItemStack> materialItems, List<Pattern> patterns, List<MaterialVariant> materials, List<ItemStack> resultItems) {
    super(TConstructEmiCategories.PART_BUILDER, id, 121, 36);
    this.recipe = recipe;
    this.materialItems = materialItems;
    this.patternItems = recipe.getPatternItems();
    this.patterns = patterns;
    this.materials = materials;
    this.resultItems = resultItems;
    this.reusablePattern = !patternItems.isEmpty() && patternItems.stream().allMatch(stack -> stack.is(TinkerTags.Items.REUSABLE_PATTERNS));

    // lookup lists
    if (!materialItems.isEmpty()) {
      this.inputs.add(TConstructEmiHelper.itemIngredient(materialItems));
    }
    // materials are inputs like in JEI, so the material name looks up its part builder recipes
    if (!materials.isEmpty()) {
      this.inputs.add(EmiIngredient.of(materials.stream().map(MaterialEmiStack::new).toList()));
    }
    if (!patternItems.isEmpty()) {
      (reusablePattern ? this.catalysts : this.inputs).add(TConstructEmiHelper.itemIngredient(patternItems));
    }
    // patterns are inputs like in JEI, so the pattern button looks up every part made with it
    if (!patterns.isEmpty()) {
      this.inputs.add(EmiIngredient.of(patterns.stream().map(PatternEmiStack::new).toList()));
    }
    List<ItemStack> hiddenInputs = recipe.getHiddenInputs();
    if (!hiddenInputs.isEmpty()) {
      this.inputs.add(TConstructEmiHelper.itemIngredient(hiddenInputs));
    }
    List<ItemStack> outputs = new ArrayList<>(resultItems);
    // hidden outputs stand for the result in other forms, they only belong to the recipe when it is not split
    if (resultItems.size() == recipe.getResultItems(MaterialVariant.UNKNOWN, ItemStack.EMPTY, false).size()) {
      outputs.addAll(recipe.getHiddenOutputs());
    }
    for (ItemStack output : outputs) {
      if (!output.isEmpty()) {
        this.outputs.add(EmiStack.of(output));
      }
    }
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    Font font = Minecraft.getInstance().font;

    // title, or the material name cycling with the result
    Component title = recipe.getDisplayTitle();
    if (!materials.isEmpty()) {
      widgets.add(TConstructEmiHelper.customSlot(materials.stream().map(MaterialEmiStack::new).toList(), 3, 2, 118, 10,
        (graphics, stack) -> stack.renderTitle(graphics), MaterialEmiStack::getTitleTooltip));
    } else if (title != null) {
      widgets.addText(title, 3, 2, -1, true);
      List<Component> tooltip = recipe.getTooltip();
      if (!tooltip.isEmpty()) {
        widgets.addTooltipText(tooltip, 3, 2, 118, 9);
      }
    }

    // material item, with the ingot pattern as a placeholder when there is none
    if (materialItems.isEmpty()) {
      widgets.addSlot(EmiStack.EMPTY, 24, 15);
      widgets.addDrawable(25, 16, 16, 16, (graphics, mouseX, mouseY, delta) -> GuiUtil.renderPattern(graphics, Patterns.INGOT, 0, 0));
    } else {
      widgets.add(TConstructEmiHelper.slot(materialItems, 24, 15));
    }

    // pattern items, reusable or consumed
    widgets.add(TConstructEmiHelper.slot(patternItems, 3, 15, (stack, tooltip) -> tooltip.add(stack.is(TinkerTags.Items.REUSABLE_PATTERNS) ? REUSABLE : CONSUMED))).catalyst(reusablePattern);

    // pattern button, cycling with the result
    widgets.addTexture(BACKGROUND_LOC, 45, 15, 18, 18, 45, 132);
    if (!patterns.isEmpty()) {
      int cost = recipe.getCost();
      widgets.add(TConstructEmiHelper.customSlot(patterns.stream().map(PatternEmiStack::new).toList(), 46, 16, 16, 16,
        (graphics, stack) -> GuiUtil.renderPattern(graphics, stack.getPattern(), 0, 0), stack -> {
          List<Component> tooltip = new ArrayList<>(stack.getTooltipText());
          if (cost > 0) {
            tooltip.add(Component.translatable(KEY_COST, cost).withStyle(ChatFormatting.GRAY));
          }
          return tooltip;
        }));
    }

    widgets.addTexture(EmiTexture.EMPTY_ARROW, 66, 15);
    widgets.add(TConstructEmiHelper.slot(resultItems, 91, 10)).large(true).recipeContext(this);
  }
}
