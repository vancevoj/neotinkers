package neotinkers.legacy.mc;

import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Tier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;

import java.util.List;

/** Item methods whose parameters changed in 1.21.1, and the converters the override bridges use. */
public final class LegacyItems {
    private LegacyItems() {
    }

    /** Tooltip bridges: the legacy tooltip got the level. */
    public static Level level(Item.TooltipContext context) {
        return context.level();
    }

    public static Item.TooltipContext tooltipContext(Level level) {
        return Item.TooltipContext.of(level);
    }

    public static BlockGetter blockGetter(Item.TooltipContext context) {
        return context.level();
    }

    public static Item.TooltipContext tooltipContextOf(BlockGetter getter) {
        return getter instanceof Level level ? Item.TooltipContext.of(level) : Item.TooltipContext.EMPTY;
    }

    public static void appendHoverText(Item item, ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        item.appendHoverText(stack, Item.TooltipContext.of(level), tooltip, flag);
    }

    public static int getUseDuration(Item item, ItemStack stack) {
        return item.getUseDuration(stack, null);
    }

    public static AbstractArrow createArrow(ArrowItem item, Level level, ItemStack ammo, LivingEntity shooter) {
        return item.createArrow(level, ammo, shooter, null);
    }

    /** Meat is an item tag in 1.21.1, not a food property. */
    public static FoodProperties.Builder meat(FoodProperties.Builder builder) {
        return builder;
    }

    /** 1.20.1 mining level (0 wood, 1 stone, 2 iron, 3 diamond, 4 netherite) to the 1.21.1 tag of blocks it cannot mine. */
    public static TagKey<Block> incorrectBlocksForLevel(int level) {
        return switch (level) {
            case 0 -> BlockTags.INCORRECT_FOR_WOODEN_TOOL;
            case 1 -> BlockTags.INCORRECT_FOR_STONE_TOOL;
            case 2 -> BlockTags.INCORRECT_FOR_IRON_TOOL;
            case 3 -> BlockTags.INCORRECT_FOR_DIAMOND_TOOL;
            default -> level < 0 ? BlockTags.INCORRECT_FOR_WOODEN_TOOL : BlockTags.INCORRECT_FOR_NETHERITE_TOOL;
        };
    }

    /** The other way round, for legacy code asking a tier for its level. */
    public static int tierLevel(Tier tier) {
        TagKey<Block> tag = tier.getIncorrectBlocksForDrops();
        if (tag == BlockTags.INCORRECT_FOR_WOODEN_TOOL || tag == BlockTags.INCORRECT_FOR_GOLD_TOOL) {
            return 0;
        } else if (tag == BlockTags.INCORRECT_FOR_STONE_TOOL) {
            return 1;
        } else if (tag == BlockTags.INCORRECT_FOR_IRON_TOOL) {
            return 2;
        } else if (tag == BlockTags.INCORRECT_FOR_DIAMOND_TOOL) {
            return 3;
        }
        return 4;
    }
}
