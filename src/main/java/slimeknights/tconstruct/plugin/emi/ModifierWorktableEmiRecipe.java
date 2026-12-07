package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.client.modifiers.ModifierIconManager;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.recipe.worktable.IModifierWorktableRecipe;

import java.util.ArrayList;
import java.util.List;

/**
 * EMI recipe for the modifier worktable, same as {@link slimeknights.tconstruct.plugin.jei.modifiers.ModifierWorktableCategory}.
 */
public class ModifierWorktableEmiRecipe extends BasicEmiRecipe {
  private static final ResourceLocation BACKGROUND_LOC = TConstruct.getResource("textures/gui/jei/tinker_station.png");
  private static final String KEY_MODIFIER = "jei.tconstruct.modifier_ingredient";

  private final IModifierWorktableRecipe recipe;
  private final List<ItemStack> tools;
  private final List<ModifierEntry> modifiers;

  public ModifierWorktableEmiRecipe(ResourceLocation id, IModifierWorktableRecipe recipe) {
    super(TConstructEmiCategories.MODIFIER_WORKTABLE, id, 121, 35);
    this.recipe = recipe;
    this.tools = recipe.getInputTools();
    this.modifiers = recipe.getModifierOptions(null);

    if (!tools.isEmpty()) {
      (recipe.isToolInput() ? this.inputs : this.catalysts).add(TConstructEmiHelper.itemIngredient(tools));
    }
    for (int i = 0; i < 2; i++) {
      List<ItemStack> stacks = recipe.getDisplayItems(i);
      if (!stacks.isEmpty()) {
        this.inputs.add(TConstructEmiHelper.itemIngredient(stacks));
      }
    }
    // the modifiers are the result, or what the recipe works on, as in JEI
    for (ModifierEntry modifier : modifiers) {
      if (recipe.isModifierOutput()) {
        this.outputs.add(new ModifierEmiStack(modifier));
      } else {
        this.catalysts.add(new ModifierEmiStack(modifier));
      }
    }
  }

  /** Tooltip for a modifier option, same as the JEI modifier ingredient in lists */
  private static List<Component> optionTooltip(ModifierEntry entry) {
    List<Component> list = new ArrayList<>();
    list.add(Component.translatable(KEY_MODIFIER, Component.translatable(entry.getModifier().getTranslationKey())));
    list.addAll(entry.getModifier().getDescriptionList());
    if (Minecraft.getInstance().options.advancedItemTooltips) {
      list.add(Component.literal(entry.getId().toString()).withStyle(ChatFormatting.DARK_GRAY));
    }
    return list;
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    // the background includes the slot frames and the modifier button
    widgets.addTexture(BACKGROUND_LOC, 0, 0, 121, 35, 0, 166);

    // title, hovering shows the description
    widgets.addText(recipe.getTitle(), 3, 2, 0x404040, false);
    widgets.addTooltipText(List.of(recipe.getDescription(null)), 0, 2, 121, 11);

    // tool, cycling with the modifier when the recipe links them
    if (tools.isEmpty()) {
      widgets.addTexture(BACKGROUND_LOC, 23, 16, 16, 16, 128, 0);
    } else {
      widgets.add(TConstructEmiHelper.slot(tools, 22, 15)).drawBack(false).catalyst(!recipe.isToolInput());
    }

    // inputs, with the slot icon when empty
    for (int i = 0; i < 2; i++) {
      List<ItemStack> stacks = recipe.getDisplayItems(i);
      int x = 43 + i * 18;
      if (stacks.isEmpty()) {
        widgets.addTexture(BACKGROUND_LOC, x, 16, 16, 16, 176 + i * 32, 0);
      } else {
        widgets.add(TConstructEmiHelper.slot(stacks, x - 1, 15)).drawBack(false);
      }
    }

    // modifier options, shown as their icons, cycling with the tool when the recipe links them
    if (!modifiers.isEmpty()) {
      List<ModifierEmiStack> stacks = modifiers.stream().map(ModifierEmiStack::new).toList();
      widgets.add(TConstructEmiHelper.customSlot(stacks, 82, 16, 16, 16,
        (graphics, stack) -> ModifierIconManager.renderIcon(graphics, stack.getEntry().getModifier(), 0, 0, 100, 16),
        stack -> optionTooltip(stack.getEntry()))).catalyst(!recipe.isModifierOutput());
    }
  }
}
