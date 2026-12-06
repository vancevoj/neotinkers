package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.render.EmiTooltipComponents;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.serializer.EmiStackSerializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.TooltipFlag;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.tools.SlotType;
import slimeknights.tconstruct.library.tools.SlotType.SlotCount;

import java.util.ArrayList;
import java.util.List;

/**
 * A modifier slot type as an EMI stack, the EMI version of the JEI slot ingredient. Lets a slot type be looked up for
 * the modifiers that use it and the recipes that add it. Compares by slot type, ignoring the count.
 */
public class SlotEmiStack extends EmiStack {
  private final SlotType type;
  private final int count;

  public SlotEmiStack(SlotType type, int count) {
    this.type = type;
    this.count = count;
  }

  public SlotEmiStack(SlotCount slots) {
    this(slots.type(), slots.count());
  }

  @Override
  public EmiStack copy() {
    SlotEmiStack copy = new SlotEmiStack(type, count);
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
    return type;
  }

  @Override
  public ResourceLocation getId() {
    return TConstruct.getResource(type.getName());
  }

  @Override
  public Component getName() {
    return type.getDisplayName();
  }

  @Override
  public List<Component> getTooltipText() {
    return EmiSlotRenderer.getIngredientTooltip(type, Minecraft.getInstance().options.advancedItemTooltips ? TooltipFlag.ADVANCED : TooltipFlag.NORMAL);
  }

  @Override
  public List<ClientTooltipComponent> getTooltip() {
    List<ClientTooltipComponent> tooltip = new ArrayList<>(TConstructEmiHelper.lines(getTooltipText()));
    EmiTooltipComponents.appendModName(tooltip, TConstruct.MOD_ID);
    tooltip.addAll(super.getTooltip());
    return tooltip;
  }

  @Override
  public void render(GuiGraphics graphics, int x, int y, float delta, int flags) {
    if ((flags & RENDER_ICON) != 0) {
      EmiSlotRenderer.renderSprite(graphics, type, x, y);
    }
  }

  /** Saves slot stacks in EMI favorites */
  public enum Serializer implements EmiStackSerializer<SlotEmiStack> {
    INSTANCE;

    @Override
    public String getType() {
      return "tconstruct_slot";
    }

    @Override
    public EmiStack create(ResourceLocation id, DataComponentPatch components, long amount) {
      SlotType type = SlotType.getIfPresent(id.getPath());
      if (type == null) {
        return EmiStack.EMPTY;
      }
      EmiStack stack = new SlotEmiStack(type, 1);
      stack.setAmount(amount);
      return stack;
    }
  }
}
