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
import slimeknights.tconstruct.library.client.modifiers.ModifierIconManager;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;

import java.util.ArrayList;
import java.util.List;

/**
 * A modifier as an EMI stack, the EMI version of the JEI modifier ingredient. Shown in the index so clicking a modifier
 * shows how to add it, and used by the modifier, worktable and catalyst displays. Compares by modifier ID.
 */
public class ModifierEmiStack extends EmiStack {
  private static final String KEY_MODIFIER = "jei.tconstruct.modifier_ingredient";

  private final ModifierEntry entry;

  public ModifierEmiStack(ModifierEntry entry) {
    this.entry = entry;
  }

  /** Gets the modifier entry */
  public ModifierEntry getEntry() {
    return entry;
  }

  @Override
  public EmiStack copy() {
    ModifierEmiStack copy = new ModifierEmiStack(entry);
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
    return new Key(entry.getId());
  }

  @Override
  public ResourceLocation getId() {
    return entry.getId();
  }

  @Override
  public Component getName() {
    return Component.translatable(entry.getModifier().getTranslationKey());
  }

  @Override
  public List<Component> getTooltipText() {
    // same as the JEI modifier ingredient in lists, the name without its color
    List<Component> list = new ArrayList<>();
    list.add(Component.translatable(KEY_MODIFIER, getName()));
    list.addAll(entry.getModifier().getDescriptionList());
    if (Minecraft.getInstance().options.advancedItemTooltips) {
      list.add(Component.literal(entry.getId().toString()).withStyle(ChatFormatting.DARK_GRAY));
    }
    return list;
  }

  @Override
  public List<ClientTooltipComponent> getTooltip() {
    List<ClientTooltipComponent> tooltip = new ArrayList<>(TConstructEmiHelper.lines(getTooltipText()));
    EmiTooltipComponents.appendModName(tooltip, entry.getId().getNamespace());
    tooltip.addAll(super.getTooltip());
    return tooltip;
  }

  @Override
  public void render(GuiGraphics graphics, int x, int y, float delta, int flags) {
    if ((flags & RENDER_ICON) != 0) {
      ModifierIconManager.renderIcon(graphics, entry.getModifier(), x, y, 100, 16);
    }
  }

  /** Key of a modifier, its own type so it never matches another stack with the same ID (materials, patterns) */
  private record Key(ModifierId id) {}

  /** Saves modifier stacks in EMI favorites */
  public enum Serializer implements EmiStackSerializer<ModifierEmiStack> {
    INSTANCE;

    @Override
    public String getType() {
      return "tconstruct_modifier";
    }

    @Override
    public EmiStack create(ResourceLocation id, DataComponentPatch components, long amount) {
      ModifierId modifier = new ModifierId(id);
      if (!ModifierManager.INSTANCE.contains(modifier)) {
        return EmiStack.EMPTY;
      }
      EmiStack stack = new ModifierEmiStack(new ModifierEntry(modifier, 1));
      stack.setAmount(amount);
      return stack;
    }
  }
}
