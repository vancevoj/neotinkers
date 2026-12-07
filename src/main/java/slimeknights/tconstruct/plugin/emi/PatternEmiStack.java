package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.render.EmiTooltipComponents;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.serializer.EmiStackSerializer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import slimeknights.tconstruct.library.client.GuiUtil;
import slimeknights.tconstruct.library.recipe.partbuilder.Pattern;

import java.util.ArrayList;
import java.util.List;

/**
 * A part builder pattern as an EMI stack, the EMI version of the JEI pattern ingredient. Like in JEI it is not in the
 * index, it is an input of the part builder recipes, so clicking the pattern button shows every part made with it.
 */
public class PatternEmiStack extends EmiStack {
  private final Pattern pattern;

  public PatternEmiStack(Pattern pattern) {
    this.pattern = pattern;
  }

  /** Gets the pattern */
  public Pattern getPattern() {
    return pattern;
  }

  @Override
  public EmiStack copy() {
    PatternEmiStack copy = new PatternEmiStack(pattern);
    copy.setAmount(getAmount());
    copy.setChance(getChance());
    copy.setRemainder(getRemainder().copy());
    return copy;
  }

  @Override
  public boolean isEmpty() {
    return false;
  }

  @Override
  public DataComponentPatch getComponentChanges() {
    return DataComponentPatch.EMPTY;
  }

  @Override
  public Object getKey() {
    return new Key(pattern);
  }

  @Override
  public ResourceLocation getId() {
    return pattern;
  }

  @Override
  public Component getName() {
    return pattern.getDisplayName();
  }

  @Override
  public List<Component> getTooltipText() {
    // same as the JEI pattern ingredient
    List<Component> list = new ArrayList<>(2);
    list.add(pattern.getDisplayName());
    if (Minecraft.getInstance().options.advancedItemTooltips) {
      list.add(Component.literal(pattern.toString()).withStyle(ChatFormatting.DARK_GRAY));
    }
    return list;
  }

  @Override
  public List<ClientTooltipComponent> getTooltip() {
    List<ClientTooltipComponent> tooltip = new ArrayList<>(TConstructEmiHelper.lines(getTooltipText()));
    EmiTooltipComponents.appendModName(tooltip, pattern.getNamespace());
    tooltip.addAll(super.getTooltip());
    return tooltip;
  }

  @Override
  public void render(GuiGraphics graphics, int x, int y, float delta, int flags) {
    if ((flags & RENDER_ICON) != 0) {
      GuiUtil.renderPattern(graphics, pattern, x, y);
    }
  }

  /** Key of a pattern, its own type so it never matches another stack with the same ID (modifiers, materials) */
  private record Key(Pattern pattern) {}

  /** Saves pattern stacks in EMI favorites */
  public enum Serializer implements EmiStackSerializer<PatternEmiStack> {
    INSTANCE;

    @Override
    public String getType() {
      return "tconstruct_pattern";
    }

    @Override
    public EmiStack create(ResourceLocation id, DataComponentPatch components, long amount) {
      EmiStack stack = new PatternEmiStack(new Pattern(id));
      stack.setAmount(amount);
      return stack;
    }
  }
}
