package neotinkers.legacy.forge.common;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import slimeknights.tconstruct.library.utils.HarvestTiers;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Forge's {@code TierSortingRegistry}. Minecraft 1.21.1 has no tier order any more (a tier is defined by the blocks it
 * cannot mine, {@link Tier#getIncorrectBlocksForDrops()}), so the order here is Forge's default order of the vanilla
 * tiers and the drop check uses the 1.21.1 tag.
 */
public final class TierSortingRegistry {
    private static final List<Tier> SORTED = List.of(Tiers.WOOD, Tiers.GOLD, Tiers.STONE, Tiers.IRON, Tiers.DIAMOND, Tiers.NETHERITE);

    /** Tiers addons registered, by name: materials can name them as harvest tiers (through Neo Tinkers' tier lookup) */
    private static final Map<ResourceLocation, Tier> ADDED = new ConcurrentHashMap<>();
    private static final Map<Tier, ResourceLocation> NAMES = new ConcurrentHashMap<>();

    static {
        HarvestTiers.registerLookup(ADDED::get, NAMES::get);
    }

    private TierSortingRegistry() {
    }

    /**
     * Forge sorted the tier between the given ones; 1.21.1 tiers have no order (a tier is the blocks it cannot mine), so
     * the tier is only remembered by name for lookups.
     */
    public static Tier registerTier(Tier tier, ResourceLocation name, List<Object> after, List<Object> before) {
        ADDED.put(name, tier);
        NAMES.put(tier, name);
        return tier;
    }

    public static List<Tier> getSortedTiers() {
        return SORTED;
    }

    public static boolean isTierSorted(Tier tier) {
        return SORTED.contains(tier);
    }

    public static boolean isCorrectTierForDrops(Tier tier, BlockState state) {
        return !state.is(tier.getIncorrectBlocksForDrops());
    }

    public static List<Tier> getTiersLowerThan(Tier tier) {
        int index = SORTED.indexOf(tier);
        return index < 0 ? List.of() : new ArrayList<>(SORTED.subList(0, index));
    }

    @Nullable
    public static Tier byName(ResourceLocation name) {
        if (ADDED.containsKey(name)) {
            return ADDED.get(name);
        }
        for (Tier tier : SORTED) {
            if (name.equals(getName(tier))) {
                return tier;
            }
        }
        return null;
    }

    @Nullable
    public static ResourceLocation getName(Tier tier) {
        if (NAMES.containsKey(tier)) {
            return NAMES.get(tier);
        }
        return tier instanceof Tiers vanilla ? ResourceLocation.withDefaultNamespace(vanilla.name().toLowerCase(Locale.ROOT)) : null;
    }
}
