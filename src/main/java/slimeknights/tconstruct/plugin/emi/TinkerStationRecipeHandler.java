package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.tools.definition.ModifiableArmorMaterial;
import slimeknights.tconstruct.tables.menu.TinkerStationContainerMenu;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * EMI "+" recipe transfer for the tinker station and anvils, the EMI version of
 * {@link slimeknights.tconstruct.plugin.jei.transfer.TinkerStationTransferInfo}: modifier and tool building recipes
 * fill the input slots in order, the tool is placed by the player.
 */
public class TinkerStationRecipeHandler implements StandardRecipeHandler<TinkerStationContainerMenu> {
  private static final Component TOO_LARGE = TConstruct.makeTranslation("jei", "tinker_station.too_large");

  /** Recipes that can fill the tinker station */
  public interface Transferable {
    /** Inputs for each station input slot in order, empty for none */
    List<EmiIngredient> getStationInputs();
  }

  @Override
  public List<Slot> getInputSources(TinkerStationContainerMenu handler) {
    // the input slots so EMI can rearrange them, then everything past the tool, result, armor and offhand slots
    List<Slot> slots = new ArrayList<>(handler.getInputSlots());
    int start = playerStart(handler);
    for (int i = start; i < handler.slots.size(); i++) {
      slots.add(handler.getSlot(i));
    }
    return slots;
  }

  /** Index of the first player inventory slot, same as the JEI transfer */
  private static int playerStart(TinkerStationContainerMenu handler) {
    return handler.getInputSlots().size() + 3 + ModifiableArmorMaterial.ARMOR_TYPES.length;
  }

  @Override
  public List<Slot> getCraftingSlots(TinkerStationContainerMenu handler) {
    return handler.getInputSlots();
  }

  @Nullable
  @Override
  public Slot getOutputSlot(TinkerStationContainerMenu handler) {
    // the tool slot takes the place of an output, nothing to take
    return null;
  }

  @Override
  public boolean supportsRecipe(EmiRecipe recipe) {
    EmiRecipeCategory category = recipe.getCategory();
    return recipe instanceof Transferable && (category == TConstructEmiCategories.MODIFIERS || category == TConstructEmiCategories.TOOL_BUILDING);
  }

  /** Gets the recipe trimmed to the station inputs, or null if it does not fit */
  @Nullable
  private static EmiRecipe trim(EmiRecipe recipe, TinkerStationContainerMenu handler) {
    if (!(recipe instanceof Transferable transferable)) {
      return null;
    }
    List<EmiIngredient> inputs = transferable.getStationInputs();
    int size = handler.getInputSlots().size();
    for (int i = size; i < inputs.size(); i++) {
      if (!inputs.get(i).isEmpty()) {
        return null;
      }
    }
    return new Trimmed(recipe, inputs.size() > size ? inputs.subList(0, size) : inputs);
  }

  @Override
  public boolean canCraft(EmiRecipe recipe, EmiCraftContext<TinkerStationContainerMenu> context) {
    EmiRecipe trimmed = trim(recipe, context.getScreenHandler());
    return trimmed != null && StandardRecipeHandler.super.canCraft(trimmed, context);
  }

  @Override
  public boolean craft(EmiRecipe recipe, EmiCraftContext<TinkerStationContainerMenu> context) {
    EmiRecipe trimmed = trim(recipe, context.getScreenHandler());
    return trimmed != null && StandardRecipeHandler.super.craft(trimmed, context);
  }

  @Override
  public List<ClientTooltipComponent> getTooltip(EmiRecipe recipe, EmiCraftContext<TinkerStationContainerMenu> context) {
    if (trim(recipe, context.getScreenHandler()) == null) {
      return List.of(ClientTooltipComponent.create(TOO_LARGE.getVisualOrderText()));
    }
    return StandardRecipeHandler.super.getTooltip(recipe, context);
  }

  @Override
  public void render(EmiRecipe recipe, EmiCraftContext<TinkerStationContainerMenu> context, List<Widget> widgets, GuiGraphics graphics) {
    EmiRecipe trimmed = trim(recipe, context.getScreenHandler());
    if (trimmed != null) {
      StandardRecipeHandler.super.render(trimmed, context, widgets, graphics);
    }
  }

  /** Recipe with the inputs replaced by the station inputs, everything else from the original */
  private record Trimmed(EmiRecipe recipe, List<EmiIngredient> inputs) implements EmiRecipe {
    @Override
    public EmiRecipeCategory getCategory() {
      return recipe.getCategory();
    }

    @Nullable
    @Override
    public ResourceLocation getId() {
      return recipe.getId();
    }

    @Override
    public List<EmiIngredient> getInputs() {
      return inputs;
    }

    @Override
    public List<EmiIngredient> getCatalysts() {
      return recipe.getCatalysts();
    }

    @Override
    public List<EmiStack> getOutputs() {
      return recipe.getOutputs();
    }

    @Override
    public int getDisplayWidth() {
      return recipe.getDisplayWidth();
    }

    @Override
    public int getDisplayHeight() {
      return recipe.getDisplayHeight();
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
      recipe.addWidgets(widgets);
    }

    @Override
    public boolean supportsRecipeTree() {
      return recipe.supportsRecipeTree();
    }
  }
}
