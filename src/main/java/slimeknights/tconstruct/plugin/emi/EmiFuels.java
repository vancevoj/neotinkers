package slimeknights.tconstruct.plugin.emi;

import com.mojang.datafixers.util.Pair;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.util.Lazy;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.tconstruct.common.TinkerTags;
import slimeknights.tconstruct.library.recipe.fuel.MeltingFuel;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Fuel lookup for the EMI recipes. Same as the JEI MeltingFuelHandler, which EMI cannot use: that class needs JEI's API,
 * so with EMI installed without JEI the whole EMI plugin failed to load.
 */
final class EmiFuels {
  private EmiFuels() {}

  /** Pairs of temperature and the fluids with that or greater temperature, sorted from lowest to highest temperature */
  private static List<Pair<Integer, List<FluidStack>>> fuelLookup = Collections.emptyList();
  /** Ingredient showing examples of fuels */
  private static final Ingredient FUEL_EXAMPLES = Ingredient.of(TinkerTags.Items.FUEL_EXAMPLES);
  /** List of solid fuels for solid melting examples */
  static final Lazy<List<ItemStack>> SOLID_FUELS = Lazy.of(() -> List.of(FUEL_EXAMPLES.getItems()));

  /** Updates the fuel cache, called on EMI load */
  static void setFuels(List<MeltingFuel> fuels) {
    List<MeltingFuel> sorted = fuels.stream().sorted(Comparator.comparingInt(MeltingFuel::getTemperature)).toList();
    fuelLookup = sorted.stream()
      .mapToInt(MeltingFuel::getTemperature)
      .distinct()
      .mapToObj(temperature -> Pair.of(temperature, sorted.stream()
        .filter(fuel -> fuel.getTemperature() >= temperature && !fuel.getInputs().isEmpty())
        .flatMap(fuel -> fuel.getInputs().stream())
        .toList()))
      .toList();
  }

  /** Fluid fuels hot enough for the given recipe temperature */
  static List<FluidStack> getUsableFuels(int temperature) {
    for (Pair<Integer, List<FluidStack>> pair : fuelLookup) {
      if (temperature <= pair.getFirst()) {
        return pair.getSecond();
      }
    }
    return Collections.emptyList();
  }
}
