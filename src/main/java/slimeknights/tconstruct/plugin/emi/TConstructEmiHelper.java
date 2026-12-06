package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.render.EmiTooltipComponents;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.TankWidget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.mantle.recipe.IMultiRecipe;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.recipe.display.RecipeSlot;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Shared helpers used by the Tinkers' Construct EMI recipe classes.
 * <p>
 * NOTE: EMI on NeoForge measures fluids in raw NeoForge millibuckets (its own {@code NeoForgeEmiStack.of(FluidStack)}
 * stores {@code FluidStack.getAmount()} verbatim), NOT in Fabric "droplets". Multiplying by 81 here made every
 * displayed fluid amount 81x too large and broke tank fill ratios against the mB-based capacities (issue #6), so the
 * amount is passed through unchanged.
 * <p>
 * EMI has no JEI style focus links. Instead, every list ingredient cycles on the same clock ({@link #cycle(int)}), so
 * slots built from lists of the same size and order show matching entries, which is how linked slots are displayed.
 */
public final class TConstructEmiHelper {
  private TConstructEmiHelper() {}

  /* Stacks */

  /** Wraps a NeoForge {@link FluidStack} as an EMI {@link EmiStack}, keeping the raw millibucket amount. */
  public static EmiStack fluid(FluidStack stack) {
    if (stack.isEmpty()) {
      return EmiStack.EMPTY;
    }
    return EmiStack.of(stack.getFluid(), stack.getComponentsPatch(), stack.getAmount());
  }

  /** Folds a list of fluid variants into a single ingredient for recipe lookup, skipping empty entries. */
  public static EmiIngredient fluidIngredient(List<FluidStack> stacks) {
    List<EmiIngredient> ingredients = new ArrayList<>(stacks.size());
    for (FluidStack stack : stacks) {
      if (!stack.isEmpty()) {
        ingredients.add(fluid(stack));
      }
    }
    return ingredients.isEmpty() ? EmiStack.EMPTY : EmiIngredient.of(ingredients);
  }

  /** Folds a list of item variants into a single ingredient for recipe lookup, skipping empty entries. */
  public static EmiIngredient itemIngredient(List<ItemStack> stacks) {
    List<EmiIngredient> ingredients = new ArrayList<>(stacks.size());
    for (ItemStack stack : stacks) {
      if (!stack.isEmpty()) {
        ingredients.add(EmiStack.of(stack));
      }
    }
    return ingredients.isEmpty() ? EmiStack.EMPTY : EmiIngredient.of(ingredients);
  }

  /** Index currently shown for a list of the given size, the same clock EMI uses for its list ingredients */
  public static int cycle(int size) {
    return size <= 1 ? 0 : (int)(System.currentTimeMillis() / 1000 % size);
  }

  /** Gets the entry currently shown from a list, or the fallback if empty */
  public static <T> T current(List<T> list, T fallback) {
    return list.isEmpty() ? fallback : list.get(cycle(list.size()));
  }


  /* Recipes */

  /**
   * A display recipe for EMI with a stable ID.
   * @param id       Recipe ID, synthetic (path starting with a slash) for recipes expanded from a multi recipe
   * @param recipe   Display recipe
   * @param holder   Recipe holder the display came from
   */
  public record Display<C>(ResourceLocation id, C recipe, RecipeHolder<?> holder) {}

  /**
   * Creates a synthetic recipe ID, EMI convention is a path starting with a slash.
   * @param prefix  Prefix for the path, usually the category, to keep IDs unique between categories sharing recipes
   * @param id      Source recipe ID
   * @param index   Index in the source multi recipe, or -1 for none
   */
  public static ResourceLocation syntheticId(String prefix, ResourceLocation id, int index) {
    StringBuilder path = new StringBuilder("/").append(prefix).append('/').append(id.getNamespace()).append('/').append(id.getPath());
    if (index >= 0) {
      path.append('/').append(index);
    }
    return TConstruct.getResource(path.toString());
  }

  /**
   * ID for one of several EMI recipes made from one display recipe, such as one per material.
   * @param prefix  Prefix for synthetic IDs, usually the category
   * @param id      ID of the display recipe
   * @param index   Variant index
   * @param count   Number of variants, if 1 the ID is used as is
   */
  public static ResourceLocation variantId(String prefix, ResourceLocation id, int index, int count) {
    if (count <= 1) {
      return id;
    }
    if (id.getPath().startsWith("/")) {
      return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "/" + index);
    }
    return syntheticId(prefix, id, index);
  }

  /**
   * Gets all display recipes for a recipe type, the same list as {@link slimeknights.mantle.recipe.helper.RecipeHelper#getJEIRecipes(RegistryAccess, RecipeManager, RecipeType, Class)}
   * gives JEI: multi recipes are expanded into their child recipes, sorted with plain recipes first, then by ID.
   * @param access   Registry access
   * @param manager  Recipe manager
   * @param type     Recipe type
   * @param clazz    Display class to filter to
   * @param prefix   If non-null, every recipe gets a synthetic ID with this prefix. If null, plain recipes keep their own ID.
   */
  public static <I extends RecipeInput, T extends Recipe<I>, C> List<Display<C>> getDisplays(RegistryAccess access, RecipeManager manager, RecipeType<T> type, Class<C> clazz, @Nullable String prefix) {
    List<Display<C>> displays = new ArrayList<>();
    String path = prefix != null ? prefix : type.toString().replace(':', '_');
    manager.getAllRecipesFor(type).stream()
      .sorted(Comparator.<RecipeHolder<T>,Boolean>comparing(holder -> holder.value() instanceof IMultiRecipe<?>).thenComparing(RecipeHolder::id))
      .forEach(holder -> {
        Recipe<?> recipe = holder.value();
        if (recipe instanceof IMultiRecipe<?> multi) {
          List<?> children;
          try {
            children = multi.getRecipes(access);
          } catch (Exception e) {
            // a broken entry in an external registry should only drop this one recipe, as JEI does
            TConstruct.LOG.error("Failed to fetch EMI recipes for multi recipe {}", holder.id(), e);
            return;
          }
          for (int i = 0; i < children.size(); i++) {
            Object child = children.get(i);
            if (clazz.isInstance(child)) {
              displays.add(new Display<>(syntheticId(path, holder.id(), i), clazz.cast(child), holder));
            }
          }
        } else if (clazz.isInstance(recipe)) {
          ResourceLocation id = prefix != null ? syntheticId(prefix, holder.id(), -1) : holder.id();
          displays.add(new Display<>(id, clazz.cast(recipe), holder));
        }
      });
    return displays;
  }


  /* Tooltips */

  /** Converts text lines to tooltip components */
  public static List<ClientTooltipComponent> lines(List<Component> lines) {
    List<ClientTooltipComponent> components = new ArrayList<>(lines.size());
    for (Component line : lines) {
      components.add(ClientTooltipComponent.create(line.getVisualOrderText()));
    }
    return components;
  }

  /**
   * Creates a slot that shows the given stacks one at a time on the shared clock, so slots with lists of the same size
   * show matching entries. Tooltips and lookups use the stack currently shown, like JEI.
   * @param items  Items in display order, empty stacks show an empty slot
   * @param extra  Adds tooltip lines for the shown item, null for none
   */
  public static SlotWidget slot(List<ItemStack> items, int x, int y, @Nullable BiConsumer<ItemStack,List<Component>> extra) {
    List<EmiStack> stacks = new ArrayList<>(items.size());
    for (ItemStack item : items) {
      stacks.add(item.isEmpty() ? EmiStack.EMPTY : EmiStack.of(item));
    }
    return new SlotWidget(stacks.isEmpty() ? EmiStack.EMPTY : stacks.get(0), x, y) {
      @Override
      public EmiIngredient getStack() {
        return current(stacks, EmiStack.EMPTY);
      }

      @Override
      public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        return withExtra(super.getTooltip(mouseX, mouseY), items, ItemStack.EMPTY, extra);
      }
    };
  }

  /** Creates a cycling slot without extra tooltips */
  public static SlotWidget slot(List<ItemStack> items, int x, int y) {
    return slot(items, x, y, null);
  }

  /**
   * Creates a tank that shows the given fluids one at a time on the shared clock, filled to each fluid's amount.
   * EMI's own tank always draws the first fluid of an ingredient, so the shown fluid is supplied here. The position and
   * size are the area the fluid fills, as in the JEI category.
   * @param fluids    Fluids in display order
   * @param capacity  Tank capacity in millibuckets
   * @param extra     Adds tooltip lines for the shown fluid, null for none
   */
  public static TankWidget tank(List<FluidStack> fluids, int x, int y, int width, int height, long capacity, @Nullable BiConsumer<FluidStack,List<Component>> extra) {
    List<EmiStack> stacks = new ArrayList<>(fluids.size());
    for (FluidStack fluid : fluids) {
      stacks.add(fluid(fluid));
    }
    // EMI draws the fluid one pixel inside the tank bounds, JEI fills its whole area, so grow the bounds to match JEI
    return new TankWidget(stacks.isEmpty() ? EmiStack.EMPTY : stacks.get(0), x - 1, y - 1, width + 2, height + 2, capacity) {
      @Override
      public EmiIngredient getStack() {
        return current(stacks, EmiStack.EMPTY);
      }

      @Override
      public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        return withExtra(super.getTooltip(mouseX, mouseY), fluids, FluidStack.EMPTY, extra);
      }
    };
  }

  /** Draws a stack in a custom slot, at 0,0 of the slot */
  @FunctionalInterface
  public interface SlotDrawer<T extends EmiStack> {
    void draw(GuiGraphics graphics, T stack);
  }

  /**
   * Creates a slot with custom bounds and drawing, for ingredients JEI shows with a custom renderer (modifier names,
   * slot costs). Hovering and lookups work like any slot, on the stack currently shown.
   * @param stacks   Stacks in display order
   * @param drawer   Draws the shown stack
   * @param tooltip  Tooltip for the shown stack
   */
  public static <T extends EmiStack> SlotWidget customSlot(List<T> stacks, int x, int y, int width, int height, SlotDrawer<T> drawer, Function<T,List<Component>> tooltip) {
    return new SlotWidget(stacks.isEmpty() ? EmiStack.EMPTY : stacks.get(0), x, y) {
      @Override
      public EmiIngredient getStack() {
        return current(stacks, null) == null ? EmiStack.EMPTY : current(stacks, null);
      }

      @Override
      public Bounds getBounds() {
        return new Bounds(x, y, width, height);
      }

      @Override
      public void drawBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {}

      @Override
      public void drawStack(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        T stack = current(stacks, null);
        if (stack != null) {
          graphics.pose().pushPose();
          graphics.pose().translate(x, y, 0);
          drawer.draw(graphics, stack);
          graphics.pose().popPose();
        }
      }

      @Override
      public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        T stack = current(stacks, null);
        if (stack == null) {
          return List.of();
        }
        List<ClientTooltipComponent> lines = new ArrayList<>(lines(tooltip.apply(stack)));
        EmiTooltipComponents.appendModName(lines, stack.getId().getNamespace());
        return lines;
      }
    };
  }

  /** Adds extra tooltip lines for the entry currently shown */
  private static <T> List<ClientTooltipComponent> withExtra(List<ClientTooltipComponent> tooltip, List<T> list, T empty, @Nullable BiConsumer<T,List<Component>> extra) {
    if (extra == null || list.isEmpty()) {
      return tooltip;
    }
    List<Component> lines = new ArrayList<>();
    extra.accept(current(list, empty), lines);
    if (lines.isEmpty()) {
      return tooltip;
    }
    List<ClientTooltipComponent> combined = new ArrayList<>(tooltip);
    combined.addAll(lines(lines));
    return combined;
  }


  /* Dynamic slots */

  /** Simple holder for {@link RecipeSlot}, used to run a display recipe's slot update logic ahead of time */
  public static final class SimpleSlot<T> implements RecipeSlot<T> {
    private final T empty;
    private T value;

    public SimpleSlot(T value, T empty) {
      this.value = value;
      this.empty = empty;
    }

    @Override
    public T get() {
      return value;
    }

    @Override
    public void set(T ingredient) {
      this.value = ingredient;
    }

    @Override
    public void set(List<T> ingredients) {
      this.value = ingredients.isEmpty() ? empty : ingredients.get(0);
    }
  }

  /** Item slot holder */
  public static SimpleSlot<ItemStack> itemSlot(ItemStack stack) {
    return new SimpleSlot<>(stack, ItemStack.EMPTY);
  }

  /** Fluid slot holder */
  public static SimpleSlot<FluidStack> fluidSlot(FluidStack stack) {
    return new SimpleSlot<>(stack, FluidStack.EMPTY);
  }

  /** Gets the entry for step {@code i} of a cycle through the list, or the fallback if empty */
  public static <T> T step(List<T> list, int i, T fallback) {
    return list.isEmpty() ? fallback : list.get(i % list.size());
  }

  /** Largest size of the given lists, at least 1 */
  public static int steps(List<?>... lists) {
    int max = 1;
    for (List<?> list : lists) {
      max = Math.max(max, list.size());
    }
    return max;
  }
}
