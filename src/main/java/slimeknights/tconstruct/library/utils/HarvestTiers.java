package slimeknights.tconstruct.library.utils;

import com.google.common.collect.Maps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.state.BlockState;
import slimeknights.mantle.client.ResourceColorManager;
import slimeknights.mantle.data.listener.ISafeManagerReloadListener;
import slimeknights.tconstruct.TConstruct;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Map;

/**
 * Harvest level display names
 */
public class HarvestTiers {
  private HarvestTiers() {}

  /** Tiers added by other mods (for example JSON Things item tiers), looked up by ID: 1.21 has no tier registry */
  private static final List<Function<ResourceLocation, Tier>> LOOKUPS = new CopyOnWriteArrayList<>();
  /** IDs of tiers added by other mods */
  private static final List<Function<Tier, ResourceLocation>> ID_LOOKUPS = new CopyOnWriteArrayList<>();
  /** Tiers found through the tools made from them, see {@link #fromTools(ResourceLocation)} */
  private static final Map<ResourceLocation, Tier> TOOL_TIERS = new ConcurrentHashMap<>();
  /** IDs of tiers found through their tools, so stats naming them can sync to clients */
  private static final Map<Tier, ResourceLocation> TOOL_TIER_IDS = new ConcurrentHashMap<>();
  /** Tool names tried when looking up a tier through its tools */
  private static final String[] TOOL_SUFFIXES = {"_pickaxe", "_sword", "_axe", "_shovel", "_hoe"};

  /**
   * Registers a source of tiers beyond the vanilla ones, so materials can name them by ID.
   * @param byId  Tier for an ID, or null if this source has none
   * @param idOf  ID of a tier, or null if this source does not know it
   */
  public static void registerLookup(Function<ResourceLocation, Tier> byId, Function<Tier, ResourceLocation> idOf) {
    LOOKUPS.add(byId);
    ID_LOOKUPS.add(idOf);
  }

  /** Cache of name for each tier */
  private static final Map<Tier, Component> harvestLevelNames = Maps.newHashMap();
  /** Listener to clear name cache so we get new colors */
  public static final ISafeManagerReloadListener RELOAD_LISTENER = manager -> harvestLevelNames.clear();

  /**
   * Gets a name for the given tier.
   * <p>
   * TODO(neoport): TierSortingRegistry was removed in 1.21 along with its name registry. Vanilla tiers are mapped to a
   * minecraft namespaced ID by their enum name; any other tier falls back to a generic ID so a translation key still resolves.
   */
  private static ResourceLocation tierId(Tier tier) {
    ResourceLocation id = getId(tier);
    return id != null ? id : TConstruct.getResource("unknown");
  }

  /**
   * Gets the ID for the given tier, replacement for {@code TierSortingRegistry.getName}.
   * <p>
   * TODO(neoport): TierSortingRegistry removed in 1.21; only vanilla tiers have a stable ID. Returns null for unknown tiers.
   */
  @Nullable
  public static ResourceLocation getId(Tier tier) {
    if (tier instanceof Tiers vanilla) {
      return ResourceLocation.fromNamespaceAndPath("minecraft", vanilla.name().toLowerCase(Locale.ROOT));
    }
    for (Function<Tier, ResourceLocation> lookup : ID_LOOKUPS) {
      ResourceLocation id = lookup.apply(tier);
      if (id != null) {
        return id;
      }
    }
    return TOOL_TIER_IDS.get(tier);
  }

  /**
   * Gets the tier for the given ID, replacement for {@code TierSortingRegistry.byName}.
   * <p>
   * TODO(neoport): TierSortingRegistry removed in 1.21; only vanilla tiers are resolvable by ID. Returns null otherwise.
   */
  @Nullable
  public static Tier byName(ResourceLocation id) {
    if ("minecraft".equals(id.getNamespace())) {
      for (Tiers vanilla : Tiers.values()) {
        if (vanilla.name().toLowerCase(Locale.ROOT).equals(id.getPath())) {
          return vanilla;
        }
      }
    }
    for (Function<ResourceLocation, Tier> lookup : LOOKUPS) {
      Tier tier = lookup.apply(id);
      if (tier != null) {
        return tier;
      }
    }
    return fromTools(id);
  }

  /**
   * Finds the tier of another mod through the tools made from it, so {@code allthemodium:vibranium} is the tier of
   * {@code allthemodium:vibranium_pickaxe}. Mods named their tiers like that in 1.20.1's tier sorting registry, and material stats
   * written back then still use those names.
   */
  @Nullable
  private static Tier fromTools(ResourceLocation id) {
    Tier known = TOOL_TIERS.get(id);
    if (known != null) {
      return known;
    }
    for (String suffix : TOOL_SUFFIXES) {
      Item item = BuiltInRegistries.ITEM.getOptional(id.withSuffix(suffix)).orElse(null);
      if (item instanceof TieredItem tiered) {
        Tier tier = tiered.getTier();
        TOOL_TIERS.put(id, tier);
        TOOL_TIER_IDS.putIfAbsent(tier, id);
        return tier;
      }
    }
    return null;
  }

  /**
   * Checks if the given tier can harvest the given block for drops, replacement for {@code TierSortingRegistry.isCorrectTierForDrops}.
   * <p>
   * TODO(neoport): TierSortingRegistry removed in 1.21; cross mod tier ordering is gone. We use the vanilla incorrect-blocks tag.
   */
  public static boolean isCorrectTierForDrops(Tier tier, BlockState state) {
    return !state.is(tier.getIncorrectBlocksForDrops());
  }

  /**
   * Gets a numeric sort key for a tier so the larger and smaller helpers keep working without a sorting registry.
   * <p>
   * Mirrors the order of {@code TierSortingRegistry.getSortedTiers()} from 1.20.1: wood, gold, stone, iron, diamond,
   * netherite. Note this is not the order the vanilla enum declares, as {@link Tiers} declares gold between diamond and
   * netherite despite gold having wood's harvest level, so {@code ordinal()} would sort gold above diamond.
   * <p>
   * TODO(neoport): TierSortingRegistry removed in 1.21, true cross mod tier ordering is no longer available. Unknown
   * tiers sort below all vanilla tiers.
   */
  private static int sortKey(Tier tier) {
    if (tier instanceof Tiers vanilla) {
      return 2 * vanillaKey(vanilla);
    }
    // other tiers sort right above the strongest vanilla tier they match on attack bonus, then durability
    int key = -1;
    for (Tiers vanilla : Tiers.values()) {
      boolean atLeast = tier.getAttackDamageBonus() > vanilla.getAttackDamageBonus()
        || (tier.getAttackDamageBonus() == vanilla.getAttackDamageBonus() && tier.getUses() >= vanilla.getUses());
      if (atLeast) {
        key = Math.max(key, 2 * vanillaKey(vanilla) + 1);
      }
    }
    return key;
  }

  /** Order of the vanilla tiers in the 1.20.1 tier sorting registry */
  private static int vanillaKey(Tiers vanilla) {
    return switch (vanilla) {
      case WOOD -> 0;
      case GOLD -> 1;
      case STONE -> 2;
      case IRON -> 3;
      case DIAMOND -> 4;
      case NETHERITE -> 5;
    };
  }

  /** Makes a translation key for the given name */
  private static MutableComponent makeLevelKey(Tier tier) {
    String key = Util.makeTranslationKey("harvest_tier", tierId(tier));
    TextColor color = ResourceColorManager.getTextColor(key);
    return TConstruct.makeTranslation("stat", key).withStyle(style -> style.withColor(color));
  }

  /**
   * Gets the harvest level name for the given level number
   * @param tier  Tier
   * @return  Level name
   */
  public static Component getName(Tier tier) {
    return harvestLevelNames.computeIfAbsent(tier, n ->  makeLevelKey(tier));
  }

  /** Compares two tiers, two modded tiers above the same vanilla tier compare by attack bonus, then durability */
  private static int compare(Tier a, Tier b) {
    int diff = Integer.compare(sortKey(a), sortKey(b));
    if (diff == 0 && !(a instanceof Tiers) && !(b instanceof Tiers)) {
      diff = Float.compare(a.getAttackDamageBonus(), b.getAttackDamageBonus());
      if (diff == 0) {
        diff = Integer.compare(a.getUses(), b.getUses());
      }
    }
    return diff;
  }

  /** Gets the larger of two tiers */
  public static Tier max(Tier a, Tier b) {
    // note an unknown tier sorts below vanilla tiers, so the larger of an unknown tier and a vanilla one is the vanilla one
    if (compare(b, a) > 0) {
      return b;
    }
    return a;
  }

  /** Gets the smaller of two tiers */
  public static Tier min(Tier a, Tier b) {
    // note an unknown tier sorts below vanilla tiers, so the smaller of an unknown tier and a vanilla one is the unknown one
    if (compare(b, a) < 0) {
      return b;
    }
    return a;
  }

  /** Gets the smallest tier */
  public static Tier minTier() {
    // TODO(neoport): TierSortingRegistry removed in 1.21, the registry sorted list is gone so we default to the lowest vanilla tier
    return Tiers.WOOD;
  }
}
