package neotinkers.legacy.forge.common;

import neotinkers.legacy.mc.LegacyItems;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

import java.util.function.Supplier;

/**
 * Forge's {@code ForgeTier} (gone in NeoForge 21): a tier from a mining level, its stats and the tag of blocks that need
 * it. 1.21.1 defines a tier by the blocks it cannot mine, taken from the level like vanilla's tiers.
 */
public class ForgeTier implements Tier {
    private final int level;
    private final int uses;
    private final float speed;
    private final float attackDamageBonus;
    private final int enchantmentValue;
    private final TagKey<Block> tag;
    private final Supplier<Ingredient> repairIngredient;

    public ForgeTier(int level, int uses, float speed, float attackDamageBonus, int enchantmentValue, TagKey<Block> tag, Supplier<Ingredient> repairIngredient) {
        this.level = level;
        this.uses = uses;
        this.speed = speed;
        this.attackDamageBonus = attackDamageBonus;
        this.enchantmentValue = enchantmentValue;
        this.tag = tag;
        this.repairIngredient = repairIngredient;
    }

    public int getLevel() {
        return level;
    }

    public TagKey<Block> getTag() {
        return tag;
    }

    @Override
    public int getUses() {
        return uses;
    }

    @Override
    public float getSpeed() {
        return speed;
    }

    @Override
    public float getAttackDamageBonus() {
        return attackDamageBonus;
    }

    @Override
    public TagKey<Block> getIncorrectBlocksForDrops() {
        return LegacyItems.incorrectBlocksForLevel(level);
    }

    @Override
    public int getEnchantmentValue() {
        return enchantmentValue;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return repairIngredient.get();
    }

    @Override
    public String toString() {
        return "ForgeTier[level=" + level + ", uses=" + uses + ", speed=" + speed + ", attackDamageBonus=" + attackDamageBonus
                + ", enchantmentValue=" + enchantmentValue + ", tag=" + tag + "]";
    }
}
