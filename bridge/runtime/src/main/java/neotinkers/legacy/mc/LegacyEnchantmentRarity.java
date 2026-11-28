package neotinkers.legacy.mc;

import net.minecraft.world.item.enchantment.Enchantment;

/** Stands in for the 1.20.1 {@code Enchantment.Rarity}; 1.21.1 enchantments only have a weight. */
public enum LegacyEnchantmentRarity {
    COMMON(10),
    UNCOMMON(5),
    RARE(2),
    VERY_RARE(1);

    private final int weight;

    LegacyEnchantmentRarity(int weight) {
        this.weight = weight;
    }

    public int getWeight() {
        return weight;
    }

    /** The rarity whose weight is closest to the enchantment's. */
    public static LegacyEnchantmentRarity of(Enchantment enchantment) {
        int w = enchantment.getWeight();
        if (w >= 10) {
            return COMMON;
        } else if (w >= 5) {
            return UNCOMMON;
        } else if (w >= 2) {
            return RARE;
        }
        return VERY_RARE;
    }
}
