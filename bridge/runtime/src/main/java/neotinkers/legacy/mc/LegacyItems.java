package neotinkers.legacy.mc;

import com.mojang.datafixers.util.Pair;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BucketItem;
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
import net.minecraft.world.level.material.Fluid;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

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
        if (tier instanceof neotinkers.legacy.forge.common.ForgeTier forge) {
            return forge.getLevel();
        }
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

    /* food properties became a record */

    public static int getNutrition(FoodProperties food) {
        return food.nutrition();
    }

    /** 1.20.1 stored the modifier; 1.21.1 stores the saturation it gives (nutrition * modifier * 2) */
    public static float getSaturationModifier(FoodProperties food) {
        return food.nutrition() == 0 ? 0 : food.saturation() / (food.nutrition() * 2f);
    }

    public static List<Pair<MobEffectInstance, Float>> getEffects(FoodProperties food) {
        List<Pair<MobEffectInstance, Float>> out = new ArrayList<>();
        for (FoodProperties.PossibleEffect e : food.effects()) {
            out.add(Pair.of(e.effect(), e.probability()));
        }
        return out;
    }

    public static boolean canAlwaysEat(FoodProperties food) {
        return food.canAlwaysEat();
    }

    public static boolean isFastFood(FoodProperties food) {
        return food.eatSeconds() < 1.6f;
    }

    /** buckets took a fluid supplier on 1.20.1 */
    public static Fluid fluidOf(Supplier<? extends Fluid> fluid) {
        return fluid.get();
    }

    public static BucketItem bucketItem(Supplier<? extends Fluid> fluid, Item.Properties properties) {
        return new BucketItem(fluid.get(), properties);
    }

    /** Forge's {@code Tier.getTag()}: the blocks that need at least this tier (vanilla tiers; null for others) */
    public static TagKey<Block> tierTag(Tier tier) {
        if (tier instanceof neotinkers.legacy.forge.common.ForgeTier forge) {
            return forge.getTag();
        }
        if (tier instanceof net.minecraft.world.item.Tiers t) {
            return switch (t) {
                case STONE -> BlockTags.NEEDS_STONE_TOOL;
                case IRON -> BlockTags.NEEDS_IRON_TOOL;
                case DIAMOND -> BlockTags.NEEDS_DIAMOND_TOOL;
                case NETHERITE -> net.neoforged.neoforge.common.Tags.Blocks.NEEDS_NETHERITE_TOOL;
                default -> null;
            };
        }
        return null;
    }

    private static final net.minecraft.world.item.ArmorItem.Type[] LEGACY_ARMOR_TYPES = {net.minecraft.world.item.ArmorItem.Type.HELMET,
            net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, net.minecraft.world.item.ArmorItem.Type.LEGGINGS, net.minecraft.world.item.ArmorItem.Type.BOOTS};

    /** 1.20.1 {@code ArmorItem.Type.values()}: the four player armor types (1.21.1 added BODY, for animal armor) */
    public static net.minecraft.world.item.ArmorItem.Type[] armorTypes() {
        return LEGACY_ARMOR_TYPES.clone();
    }

    /** {@code Item.Properties.defaultDurability(n)}: 1.20.1 set no durability for 0 (1.21.1 rejects a max damage of 0). */
    public static net.minecraft.world.item.Item.Properties defaultDurability(net.minecraft.world.item.Item.Properties properties, int durability) {
        return durability > 0 ? properties.durability(durability) : properties.stacksTo(1);
    }

    /** 1.20.1 firework explosion NBT ({Type, Colors, FadeColors, Trail, Flicker}) as a 1.21.1 explosion */
    public static net.minecraft.world.item.component.FireworkExplosion fireworkExplosion(net.minecraft.nbt.CompoundTag tag) {
        return new net.minecraft.world.item.component.FireworkExplosion(
                net.minecraft.world.item.component.FireworkExplosion.Shape.byId(tag.getByte("Type")),
                it.unimi.dsi.fastutil.ints.IntList.of(tag.getIntArray("Colors")), it.unimi.dsi.fastutil.ints.IntList.of(tag.getIntArray("FadeColors")),
                tag.getBoolean("Trail"), tag.getBoolean("Flicker"));
    }

    /** {@code FireworkStarItem.appendHoverText(explosionTag, tooltip)} */
    public static void fireworkStarTooltip(net.minecraft.nbt.CompoundTag tag, java.util.List<net.minecraft.network.chat.Component> tooltip) {
        net.minecraft.world.item.component.FireworkExplosion explosion = fireworkExplosion(tag);
        explosion.addShapeNameTooltip(tooltip::add);
        explosion.addAdditionalTooltip(tooltip::add);
    }
}
