package slimeknights.tconstruct.plugin.jsonthings;

import dev.gigaherz.jsonthings.things.ThingRegistries;
import slimeknights.tconstruct.library.utils.HarvestTiers;

/** Lets materials name JSON Things item tiers as their harvest tier, as they could through the Forge tier sorting registry on 1.20.1 */
final class FlexTiers {
  private FlexTiers() {}

  static void init() {
    HarvestTiers.registerLookup(id -> ThingRegistries.TIERS.containsKey(id) ? ThingRegistries.TIERS.get(id) : null, ThingRegistries.TIERS::getKey);
  }
}
