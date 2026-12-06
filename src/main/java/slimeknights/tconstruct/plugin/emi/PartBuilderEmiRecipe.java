package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.render.EmiTexture;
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

  public PartBuilderEmiRecipe(ResourceLocation id, IDisplayPartBuilderRecipe recipe) {
    super(TConstructEmiCategories.PART_BUILDER, id, 121, 36);
    this.recipe = recipe;
    this.materialItems = recipe.getMaterialItems(MaterialVariant.UNKNOWN, ItemStack.EMPTY, false);
    this.patternItems = recipe.getPatternItems();
    this.patterns = recipe.getPatterns();
    this.materials = recipe.getMaterials(MaterialVariant.UNKNOWN, ItemStack.EMPTY, false);
    this.resultItems = recipe.getResultItems(MaterialVariant.UNKNOWN, ItemStack.EMPTY, false);
    this.reusablePattern = !patternItems.isEmpty() && patternItems.stream().allMatch(stack -> stack.is(TinkerTags.Items.REUSABLE_PATTERNS));

    // lookup lists
    if (!materialItems.isEmpty()) {
      this.inputs.add(TConstructEmiHelper.itemIngredient(materialItems));
    }
    if (!patternItems.isEmpty()) {
      (reusablePattern ? this.catalysts : this.inputs).add(TConstructEmiHelper.itemIngredient(patternItems));
    }
    List<ItemStack> hiddenInputs = recipe.getHiddenInputs();
    if (!hiddenInputs.isEmpty()) {
      this.inputs.add(TConstructEmiHelper.itemIngredient(hiddenInputs));
    }
    List<ItemStack> outputs = new ArrayList<>(resultItems);
    outputs.addAll(recipe.getHiddenOutputs());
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
      widgets.addDrawable(3, 2, 118, 10, (graphics, mouseX, mouseY, delta) -> {
        MaterialVariant material = TConstructEmiHelper.current(materials, MaterialVariant.UNKNOWN);
        graphics.drawString(font, MaterialTooltipCache.getColoredDisplayName(material.getVariant()), 0, 1, -1, true);
      });
      widgets.addTooltip((mouseX, mouseY) -> {
        MaterialVariant material = TConstructEmiHelper.current(materials, MaterialVariant.UNKNOWN);
        List<Component> tooltip = new ArrayList<>(2);
        tooltip.add(MaterialTooltipCache.getDisplayName(material.getVariant()));
        if (Minecraft.getInstance().options.advancedItemTooltips) {
          tooltip.add(Component.literal(material.getId().toString()).withStyle(ChatFormatting.DARK_GRAY));
        }
        return TConstructEmiHelper.lines(tooltip);
      }, 3, 2, 118, 10);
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
      widgets.addDrawable(46, 16, 16, 16, (graphics, mouseX, mouseY, delta) ->
        GuiUtil.renderPattern(graphics, TConstructEmiHelper.current(patterns, patterns.get(0)), 0, 0));
      int cost = recipe.getCost();
      widgets.addTooltip((mouseX, mouseY) -> {
        Pattern pattern = TConstructEmiHelper.current(patterns, patterns.get(0));
        List<Component> tooltip = new ArrayList<>(3);
        tooltip.add(pattern.getDisplayName());
        if (Minecraft.getInstance().options.advancedItemTooltips) {
          tooltip.add(Component.literal(pattern.toString()).withStyle(ChatFormatting.DARK_GRAY));
        }
        if (cost > 0) {
          tooltip.add(Component.translatable(KEY_COST, cost).withStyle(ChatFormatting.GRAY));
        }
        return TConstructEmiHelper.lines(tooltip);
      }, 46, 16, 16, 16);
    }

    widgets.addTexture(EmiTexture.EMPTY_ARROW, 66, 15);
    widgets.add(TConstructEmiHelper.slot(resultItems, 91, 10)).large(true).recipeContext(this);
  }
}
