package slimeknights.tconstruct.plugin.emi;

import net.minecraft.world.item.ItemStack;
import slimeknights.tconstruct.library.recipe.display.RecipeSlots;
import slimeknights.tconstruct.library.recipe.tinkerstation.IDisplayTinkerStationRecipe;
import slimeknights.tconstruct.plugin.emi.TConstructEmiHelper.SimpleSlot;

import java.util.ArrayList;
import java.util.List;

/**
 * Displayed stacks of a tinker station style recipe. For recipes whose slots depend on what is shown (such as repairs
 * where the result follows the shown material), each step of the cycle is computed ahead of time so the lists stay
 * aligned, which is how EMI shows what JEI does with display updates.
 * @param inputs   Input slots in order, empty lists for empty slots
 * @param without  Tool before the recipe
 * @param with     Tool after the recipe
 */
record TinkerStationLayout(List<List<ItemStack>> inputs, List<ItemStack> without, List<ItemStack> with) {
  /** Largest number of combinations computed */
  private static final int MAX_DYNAMIC = 512;

  static TinkerStationLayout of(IDisplayTinkerStationRecipe recipe, int inputCount) {
    List<List<ItemStack>> inputs = new ArrayList<>(inputCount);
    for (int i = 0; i < inputCount; i++) {
      inputs.add(recipe.getDisplayItems(i));
    }
    List<ItemStack> without = recipe.getToolWithoutModifier();
    List<ItemStack> with = recipe.getToolWithModifier();
    if (!recipe.isSlotsDynamic()) {
      return new TinkerStationLayout(inputs, without, with);
    }

    int steps = TConstructEmiHelper.steps(without, with);
    for (List<ItemStack> input : inputs) {
      steps = Math.max(steps, input.size());
    }
    steps = Math.min(steps, MAX_DYNAMIC);
    List<List<ItemStack>> inputSteps = new ArrayList<>(inputCount);
    for (int i = 0; i < inputCount; i++) {
      inputSteps.add(new ArrayList<>(steps));
    }
    List<ItemStack> withoutSteps = new ArrayList<>(steps);
    List<ItemStack> withSteps = new ArrayList<>(steps);
    for (int step = 0; step < steps; step++) {
      SimpleSlot<ItemStack> tool = TConstructEmiHelper.itemSlot(TConstructEmiHelper.step(without, step, ItemStack.EMPTY));
      SimpleSlot<ItemStack> result = TConstructEmiHelper.itemSlot(TConstructEmiHelper.step(with, step, ItemStack.EMPTY));
      List<SimpleSlot<ItemStack>> slots = new ArrayList<>(inputCount);
      for (List<ItemStack> input : inputs) {
        slots.add(TConstructEmiHelper.itemSlot(TConstructEmiHelper.step(input, step, ItemStack.EMPTY)));
      }
      recipe.onDisplayUpdate(tool, new RecipeSlots<>() {
        @Override
        public ItemStack get(int index) {
          return index < slots.size() ? slots.get(index).get() : ItemStack.EMPTY;
        }

        @Override
        public void set(int index, ItemStack ingredient) {
          if (index < slots.size()) {
            slots.get(index).set(ingredient);
          }
        }

        @Override
        public void set(int index, List<ItemStack> ingredients) {
          if (index < slots.size()) {
            slots.get(index).set(ingredients);
          }
        }
      }, result);
      withoutSteps.add(tool.get());
      withSteps.add(result.get());
      for (int i = 0; i < inputCount; i++) {
        // keep empty slots empty so their icon still shows
        if (!inputs.get(i).isEmpty()) {
          inputSteps.get(i).add(slots.get(i).get());
        }
      }
    }
    return new TinkerStationLayout(inputSteps, without.isEmpty() ? List.of() : withoutSteps, with.isEmpty() ? List.of() : withSteps);
  }
}
