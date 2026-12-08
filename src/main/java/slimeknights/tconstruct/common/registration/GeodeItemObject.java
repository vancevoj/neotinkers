package slimeknights.tconstruct.common.registration;

import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.resources.ResourceKey;
import lombok.Getter;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredHolder;
import slimeknights.mantle.registration.deferred.BlockDeferredRegister;
import slimeknights.mantle.registration.object.ItemObject;
import slimeknights.tconstruct.world.block.BuddingCrystalBlock;
import slimeknights.tconstruct.world.block.CrystalBlock;
import slimeknights.tconstruct.world.block.CrystalClusterBlock;

import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;

/** Item object for geode related blocks. Main methods represent the block */
public class GeodeItemObject extends ItemObject<Item> {
  private final Supplier<? extends Block> block;
  private final Supplier<? extends Block> budding;
  private final Supplier<? extends Block> cluster;
  private final Supplier<? extends Block> smallBud;
  private final Supplier<? extends Block> mediumBud;
  private final Supplier<? extends Block> largeBud;
  public GeodeItemObject(DeferredHolder<? super Item, ? extends Item> shard, BlockDeferredRegister register, MapColor color, ResourceKey<BlockSoundSet> blockSound, SoundEvent chimeSound, Map<BudSize,ResourceKey<BlockSoundSet>> clusterSounds, int baseLight, UnaryOperator<Item.Properties> props) {
    super(shard);
    // allow the crystals to glow optionally
    IntFunction<ToIntFunction<BlockState>> light = extra -> {
      int calculated = Math.min(extra + baseLight, 15);
      return state -> calculated;
    };
    String name = shard.getId().getPath();
    // block item properties already have the ID and block description set, apply the passed operator on top
    BiFunction<Block, Item.Properties, ? extends BlockItem> blockItem = (block, itemProps) -> new BlockItem(block, props.apply(itemProps));
    ToIntFunction<BlockState> crystalLight = light.apply(0);
    block = register.register(name + "_block", p -> new CrystalBlock(chimeSound, p), () -> BlockBehaviour.Properties.of().mapColor(color).lightLevel(crystalLight).strength(1.5F).sound(blockSound).requiresCorrectToolForDrops(), blockItem);
    budding = register.register("budding_" + name, p -> new BuddingCrystalBlock(this, chimeSound, p), () -> BlockBehaviour.Properties.of().mapColor(color).randomTicks().lightLevel(crystalLight).strength(1.5F).sound(blockSound).requiresCorrectToolForDrops().pushReaction(PushReaction.POPPED), blockItem);
    // buds
    Supplier<BlockBehaviour.Properties> budProps = () -> BlockBehaviour.Properties.of().mapColor(color).forceSolidOn().noOcclusion().randomTicks().strength(1.5F).requiresCorrectToolForDrops().pushReaction(PushReaction.POPPED);
    cluster   = register.register(name + "_cluster",         p -> new CrystalClusterBlock(chimeSound, 7, 3, p), () -> budProps.get().lightLevel(light.apply(5)).sound(clusterSounds.get(BudSize.CLUSTER)), blockItem);
    smallBud  = register.register("small_" + name + "_bud",  p -> new CrystalClusterBlock(chimeSound, 3, 3, p), () -> budProps.get().lightLevel(light.apply(1)).sound(clusterSounds.get(BudSize.SMALL)),   blockItem);
    mediumBud = register.register("medium_" + name + "_bud", p -> new CrystalClusterBlock(chimeSound, 4, 3, p), () -> budProps.get().lightLevel(light.apply(2)).sound(clusterSounds.get(BudSize.MEDIUM)),  blockItem);
    largeBud  = register.register("large_" + name + "_bud",  p -> new CrystalClusterBlock(chimeSound, 5, 3, p), () -> budProps.get().lightLevel(light.apply(4)).sound(clusterSounds.get(BudSize.LARGE)),   blockItem);
  }

  /** Gets the block form of this */
  public Block getBlock() {
    return block.get();
  }

  /** Gets the budding form of the crystal */
  public Block getBudding() {
    return budding.get();
  }

  /** Gets a specific size of bud */
  public Block getBud(BudSize size) {
    return switch (size) {
      case SMALL -> smallBud.get();
      case MEDIUM -> mediumBud.get();
      case LARGE -> largeBud.get();
      case CLUSTER -> cluster.get();
    };
  }

  /** Variants for the bud */
  public enum BudSize {
    SMALL,
    MEDIUM,
    LARGE,
    CLUSTER;

    public static final BudSize[] SIZES = {SMALL, MEDIUM, LARGE};

    @Getter
    private final String name = name().toLowerCase(Locale.ROOT);
    @Getter
    private final int size = ordinal() + 1;

    /** Gets the next bud size */
    public BudSize getNext() {
      return switch (this) {
        case SMALL -> MEDIUM;
        case MEDIUM -> LARGE;
        case LARGE -> CLUSTER;
        default -> SMALL;
      };
    }
  }
}
