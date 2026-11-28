package neotinkers.legacy.forge.common;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Forge's {@code TierSortingRegistry}. Minecraft 1.21.1 has no tier order any more (a tier is defined by the blocks it
 * cannot mine, {@link Tier#getIncorrectBlocksForDrops()}), so the order here is Forge's default order of the vanilla
 * tiers and the drop check uses the 1.21.1 tag.
 */
public final class TierSortingRegistry {
    private static final List<Tier> SORTED = List.of(Tiers.WOOD, Tiers.GOLD, Tiers.STONE, Tiers.IRON, Tiers.DIAMOND, Tiers.NETHERITE);

    private TierSortingRegistry() {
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
        for (Tier tier : SORTED) {
            if (name.equals(getName(tier))) {
                return tier;
            }
        }
        return null;
    }

    @Nullable
    public static ResourceLocation getName(Tier tier) {
        return tier instanceof Tiers vanilla ? ResourceLocation.withDefaultNamespace(vanilla.name().toLowerCase(Locale.ROOT)) : null;
    }
}
