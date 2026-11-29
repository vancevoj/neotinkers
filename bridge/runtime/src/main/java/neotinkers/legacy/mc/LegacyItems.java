package neotinkers.legacy.mc;

import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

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

    /* 1.20.1 tool constructors took the attack damage and speed; 1.21.1 takes them as attributes on the properties */

    /** The damage, speed and properties of a 1.20.1 tool constructor call, while the tier is still on the stack */
    public record ToolArgs(float damage, float speed, Item.Properties properties) {
    }

    public static ToolArgs toolArgs(int damage, float speed, Item.Properties properties) {
        return new ToolArgs(damage, speed, properties);
    }

    public static ToolArgs toolArgs(float damage, float speed, Item.Properties properties) {
        return new ToolArgs(damage, speed, properties);
    }

    public static Item.Properties swordProperties(Tier tier, ToolArgs args) {
        return args.properties().attributes(SwordItem.createAttributes(tier, (int) args.damage(), args.speed()));
    }

    public static Item.Properties diggerProperties(Tier tier, ToolArgs args) {
        return args.properties().attributes(DiggerItem.createAttributes(tier, args.damage(), args.speed()));
    }

    public static SwordItem swordItem(Tier tier, int damage, float speed, Item.Properties properties) {
        return new SwordItem(tier, properties.attributes(SwordItem.createAttributes(tier, damage, speed)));
    }

    public static PickaxeItem pickaxeItem(Tier tier, int damage, float speed, Item.Properties properties) {
        return new PickaxeItem(tier, properties.attributes(DiggerItem.createAttributes(tier, damage, speed)));
    }

    public static AxeItem axeItem(Tier tier, float damage, float speed, Item.Properties properties) {
        return new AxeItem(tier, properties.attributes(DiggerItem.createAttributes(tier, damage, speed)));
    }

    public static ShovelItem shovelItem(Tier tier, float damage, float speed, Item.Properties properties) {
        return new ShovelItem(tier, properties.attributes(DiggerItem.createAttributes(tier, damage, speed)));
    }

    public static HoeItem hoeItem(Tier tier, int damage, float speed, Item.Properties properties) {
        return new HoeItem(tier, properties.attributes(DiggerItem.createAttributes(tier, damage, speed)));
    }
}
