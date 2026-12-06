package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.TooltipFlag;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.json.IntRange;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierHooks;
import slimeknights.tconstruct.library.recipe.modifiers.adding.IDisplayModifierRecipe;
import slimeknights.tconstruct.library.tools.SlotType.SlotCount;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * EMI recipe for adding modifiers at the tinker station, same as {@link slimeknights.tconstruct.plugin.jei.modifiers.ModifierRecipeCategory}.
 */
public class ModifierEmiRecipe extends AbstractTinkerStationEmiRecipe<IDisplayModifierRecipe> {
  private static final Component TEXT_INCREMENTAL = TConstruct.makeTranslation("jei", "modifiers.incremental");
  private static final String KEY_MIN = TConstruct.makeTranslationKey("jei", "modifiers.level.min");
  private static final String KEY_MAX = TConstruct.makeTranslationKey("jei", "modifiers.level.max");
  private static final String KEY_RANGE = TConstruct.makeTranslationKey("jei", "modifiers.level.range");
  private static final String KEY_EXACT = TConstruct.makeTranslationKey("jei", "modifiers.level.exact");

  public ModifierEmiRecipe(ResourceLocation id, IDisplayModifierRecipe recipe) {
    super(TConstructEmiCategories.MODIFIERS, id, recipe, true);
  }

  /** Tooltip for a modifier: its description, plus the ID with advanced tooltips. Same as the JEI modifier ingredient. */
  public static List<Component> modifierTooltip(ModifierEntry entry) {
    List<Component> tooltip = new ArrayList<>(entry.getModifier().getDescriptionList(entry.getLevel()));
    if (Minecraft.getInstance().options.advancedItemTooltips) {
      tooltip.add(Component.literal(entry.getId().toString()).withStyle(ChatFormatting.DARK_GRAY));
    }
    return tooltip;
  }

  @Override
  @Nullable
  protected Component getVariantText() {
    Component variant = recipe.getVariant();
    if (variant != null) {
      return variant;
    }
    IntRange level = recipe.getLevel();
    int min = level.min();
    int max = level.max();
    // min being 1 means we only have a max level, checked first as max level reads better than exact
    if (min == 1) {
      if (max < ModifierEntry.VALID_LEVEL.max()) {
        return Component.translatable(KEY_MAX, max);
      }
    } else if (min == max) {
      return Component.translatable(KEY_EXACT, min);
    } else if (max == ModifierEntry.VALID_LEVEL.max()) {
      return Component.translatable(KEY_MIN, min);
    } else {
      return Component.translatable(KEY_RANGE, min, max);
    }
    return null;
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    super.addWidgets(widgets);

    // modifier name across the top, hovering shows what it does
    ModifierEntry result = recipe.getDisplayResult();
    Component name = result.getDisplayName();
    widgets.addDrawable(3, 3, 124, 10, (graphics, mouseX, mouseY, delta) -> {
      Font font = Minecraft.getInstance().font;
      graphics.drawString(font, name, (124 - font.width(name)) / 2, 1, -1, true);
    });
    widgets.addTooltip((mouseX, mouseY) -> TConstructEmiHelper.lines(modifierTooltip(result)), 3, 3, 124, 10);

    // requirements and incremental info
    Component requirementsError = result.getHook(ModifierHooks.REQUIREMENTS).requirementsError(result);
    if (requirementsError != null) {
      widgets.addTexture(BACKGROUND_LOC, 66, 58, 16, 16, 128, 17);
      widgets.addTooltipText(List.of(requirementsError), 66, 58, 16, 16);
    }
    if (recipe.isIncremental()) {
      widgets.addTexture(BACKGROUND_LOC, 83, 59, 16, 16, 128, 33);
      widgets.addTooltipText(List.of(TEXT_INCREMENTAL), 83, 59, 16, 16);
    }

    // slot cost, or slotless
    SlotCount slots = recipe.getSlots();
    widgets.addDrawable(102, 58, 24, 16, (graphics, mouseX, mouseY, delta) -> EmiSlotRenderer.render(graphics, slots));
    widgets.addTooltip((mouseX, mouseY) -> TConstructEmiHelper.lines(EmiSlotRenderer.getTooltip(slots,
      Minecraft.getInstance().options.advancedItemTooltips ? TooltipFlag.ADVANCED : TooltipFlag.NORMAL)), 102, 58, 24, 16);
  }
}
