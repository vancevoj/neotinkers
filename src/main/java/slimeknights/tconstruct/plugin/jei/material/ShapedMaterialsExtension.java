package slimeknights.tconstruct.plugin.jei.material;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import slimeknights.tconstruct.library.recipe.material.ShapedMaterialsRecipe;

import java.util.List;
import java.util.stream.IntStream;

/** Logic to show {@link ShapedMaterialsRecipe} in JEI */
public class ShapedMaterialsExtension extends MaterialsCraftingExtension<ShapedMaterialsRecipe> {
  /** {@return Instance of the shaped extension} */
  public static ShapedMaterialsExtension create() {
    return new ShapedMaterialsExtension();
  }

  @Override
  protected int[] getMaterialSlots(ShapedMaterialsRecipe recipe, Ingredient part) {
    List<Ingredient> inputs = recipe.getIngredients();
    // The pattern key and the parts list are decoded separately, so equal ingredients need not be the same object.
    return IntStream.range(0, inputs.size()).filter(i -> sameIngredient(inputs.get(i), part)).toArray();
  }

  /** Compares two decoded ingredients by their displayed stacks rather than by object identity. */
  private static boolean sameIngredient(Ingredient first, Ingredient second) {
    if (first == second) {
      return true;
    }
    ItemStack[] firstStacks = first.getItems();
    ItemStack[] secondStacks = second.getItems();
    if (firstStacks.length != secondStacks.length) {
      return false;
    }
    for (int i = 0; i < firstStacks.length; i++) {
      if (!ItemStack.isSameItemSameComponents(firstStacks[i], secondStacks[i])) {
        return false;
      }
    }
    return true;
  }

  @Override
  public int getWidth(RecipeHolder<ShapedMaterialsRecipe> holder) {
    return holder.value().getWidth();
  }

  @Override
  public int getHeight(RecipeHolder<ShapedMaterialsRecipe> holder) {
    return holder.value().getHeight();
  }
}
