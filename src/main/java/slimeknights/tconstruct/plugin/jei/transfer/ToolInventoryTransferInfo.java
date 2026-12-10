package slimeknights.tconstruct.plugin.jei.transfer;

import com.mojang.datafixers.util.Either;
import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.ints.IntSet;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.ApiStatus.Internal;
import org.jetbrains.annotations.Nullable;
import slimeknights.tconstruct.tools.TinkerTools;
import slimeknights.tconstruct.tools.menu.ReadOnlySlot;
import slimeknights.tconstruct.tools.menu.ToolContainerMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Implements transfer info for crafting from a tool inventory. Based partially on {@code mezz.jei.library.transfer.PlayerRecipeTransferHandler} */
@Internal
public class ToolInventoryTransferInfo implements IRecipeTransferHandler<ToolContainerMenu, RecipeHolder<CraftingRecipe>>, IRecipeTransferInfo<ToolContainerMenu, RecipeHolder<CraftingRecipe>> {
  /** Indexes from the crafting recipe inputs that fit into the player crafting grid when we trim the right and bottom edges. */
  private static final IntSet PLAYER_INV_INDEXES = IntArraySet.of(0, 1, 3, 4);

  private final IRecipeTransferHandlerHelper handlerHelper;
  private final IRecipeTransferHandler<ToolContainerMenu, RecipeHolder<CraftingRecipe>> handler;
  public ToolInventoryTransferInfo(IRecipeTransferHandlerHelper handlerHelper) {
    this.handlerHelper = handlerHelper;
    this.handler = handlerHelper.createUnregisteredRecipeTransferHandler(this);
  }

  @Override
  public Class<? extends ToolContainerMenu> getContainerClass() {
    return ToolContainerMenu.class;
  }

  @Override
  public Optional<MenuType<ToolContainerMenu>> getMenuType() {
    return Optional.of(TinkerTools.toolContainer.get());
  }

  @Override
  public IRecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() {
    return RecipeTypes.CRAFTING;
  }

  /**
   * Ensures the recipe can transfer and filters the recipe slots to fit within the tool crafting grid.
   * @return  Error if the recipe cannot transfer, otherwise the slots view to transfer
   */
  private Either<IRecipeTransferError,IRecipeSlotsView> filterSlots(ToolContainerMenu container, IRecipeSlotsView recipeSlotsView) {
    // if we have no crafting slots, nothing to do
    int slots = container.getToolInventoryStart() - 1;
    if (slots <= 0) {
      return Either.left(handlerHelper.createInternalError());
    }
    // must have server support
    if (!handlerHelper.recipeTransferHasServerSupport()) {
      Component tooltipMessage = Component.translatable("jei.tooltip.error.recipe.transfer.no.server");
      return Either.left(handlerHelper.createUserErrorWithTooltip(tooltipMessage));
    }

    // if we have a full crafting grid, just do the normal transfer
    if (slots >= 9) {
      return Either.right(recipeSlotsView);
    }

    // if we have a small grid, recipe must fit in the 2x2
    List<IRecipeSlotView> slotViews = recipeSlotsView.getSlotViews(RecipeIngredientRole.INPUT);
    if (!validateIngredientsOutsidePlayerGridAreEmpty(slotViews)) {
      Component tooltipMessage = Component.translatable(
        "jei.tooltip.error.recipe.transfer.too.large.player.inventory"
      );
      return Either.left(this.handlerHelper.createUserErrorWithTooltip(tooltipMessage));
    }

    // filter the crafting table input slots to player inventory input slots
    List<IRecipeSlotView> filteredSlotViews = filterSlots(slotViews);
    return Either.right(this.handlerHelper.createRecipeSlotsView(filteredSlotViews));
  }

  @Nullable
  @Override
  public IRecipeTransferError transferRecipe(IRecipeTransferContext<RecipeHolder<CraftingRecipe>,ToolContainerMenu> context, boolean doTransfer) {
    IRecipeSlotsView recipeSlots = context.getRecipeSlots();
    return filterSlots(context.getContainer(), recipeSlots).map(error -> error, filtered -> {
      // keep the original context when nothing was filtered, so JEI tracks the transfer result as usual
      IRecipeTransferContext<RecipeHolder<CraftingRecipe>,ToolContainerMenu> transferContext = filtered == recipeSlots ? context : new FilteredTransferContext<>(context, filtered);
      return this.handler.transferRecipe(transferContext, doTransfer);
    });
  }

  /** @deprecated JEI calls {@link #transferRecipe(IRecipeTransferContext, boolean)}, this is still abstract in the interface. */
  @SuppressWarnings("removal")
  @Deprecated
  @Nullable
  @Override
  public IRecipeTransferError transferRecipe(ToolContainerMenu container, RecipeHolder<CraftingRecipe> recipe, IRecipeSlotsView recipeSlotsView, Player player, boolean maxTransfer, boolean doTransfer) {
    return filterSlots(container, recipeSlotsView).map(error -> error, filtered -> this.handler.transferRecipe(container, recipe, filtered, player, maxTransfer, doTransfer));
  }

  @Override
  public boolean canHandle(ToolContainerMenu container, RecipeHolder<CraftingRecipe> recipe) {
    CraftingContainer craftingContainer = container.getCraftingContainer();
    if (craftingContainer == null) {
      return false;
    }
    // 1.21.2 removed Recipe#canCraftInDimensions: shaped recipes have their size, others need one slot per placed ingredient
    int width = craftingContainer.getWidth();
    int height = craftingContainer.getHeight();
    if (recipe.value() instanceof ShapedRecipe shaped) {
      return shaped.getWidth() <= width && shaped.getHeight() <= height;
    }
    return recipe.value().placementInfo().ingredients().size() <= width * height;
  }

  @Override
  public List<Slot> getInventorySlots(ToolContainerMenu container, RecipeHolder<CraftingRecipe> recipe) {
    List<Slot> slots = new ArrayList<>();
    int playerStart = container.getPlayerInventoryStart();
    for (int i = container.getToolInventoryStart(); i < container.slots.size(); i++) {
      Slot slot = container.getSlot(i);
      if (!(slot instanceof ReadOnlySlot)) {
        slots.add(container.getSlot(i));
      }
    }
    return slots;
  }

  @Override
  public List<Slot> getRecipeSlots(ToolContainerMenu container, RecipeHolder<CraftingRecipe> recipe) {
    // if crafting is enabled, first slot is the result. Next 4 or 9 is the grid
    // on the chance there is no grid, tool inventory start will be 0 so no slots are added
    List<Slot> slots = new ArrayList<>();
    for (int i = 1; i < container.getToolInventoryStart(); i++) {
      slots.add(container.getSlot(i));
    }
    return slots;
  }

  /** Ensures all recipe inputs are in the 2x2 grid */
  private static boolean validateIngredientsOutsidePlayerGridAreEmpty(List<IRecipeSlotView> slotViews) {
    int bound = slotViews.size();
    for (int i = 0; i < bound; i++) {
      if (!PLAYER_INV_INDEXES.contains(i)) {
        IRecipeSlotView slotView = slotViews.get(i);
        if (!slotView.isEmpty()) {
          return false;
        }
      }
    }
    return true;
  }

  /** Gets all 2x2 grid slots */
  private static List<IRecipeSlotView> filterSlots(List<IRecipeSlotView> slotViews) {
    return PLAYER_INV_INDEXES.intStream().mapToObj(slotViews::get).toList();
  }
}
