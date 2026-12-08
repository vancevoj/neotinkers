package slimeknights.tconstruct.shared.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * Dispenser behavior that places a block
 */
public class PlaceBlockDispenserBehavior implements DispenseBehavior {
  public static final PlaceBlockDispenserBehavior INSTANCE = new PlaceBlockDispenserBehavior();
  public static final MapCodec<PlaceBlockDispenserBehavior> CODEC = MapCodec.unit(INSTANCE);

  private PlaceBlockDispenserBehavior() {}

  @Override
  public DispenseResult execute(BlockSource source, ItemStack stack) {
    Level level = source.level();
    BlockPos target = source.pos().relative(source.state().getValue(DispenserBlock.FACING));
    if (level.isEmptyBlock(target) && stack.getItem() instanceof BlockItem blockItem) {
      if (!level.isClientSide()) {
        Block block = blockItem.getBlock();
        // could use getPlacementState, but that requires a context, not worth creating
        BlockState state = block.defaultBlockState();
        level.setBlock(target, state, Block.UPDATE_ALL);
        if (level.getBlockState(target).is(block)) {
          BlockItem.updateCustomBlockEntityTag(level, null, target, stack);
          block.setPlacedBy(level, target, state, null, stack);
        }
        level.gameEvent(null, GameEvent.BLOCK_PLACE, target);
        // since 26.4 block sounds are sound sets
        BlockSoundSet sound = state.getSounds(level, target, null);
        sound.placeSound().ifPresent(place -> level.playSound(null, target, place.value(), SoundSource.BLOCKS, (sound.volume() + 1.0F) / 2.0F, sound.pitch() * 0.8F));
      }
      stack.shrink(1);
      return DispenseResult.success(stack);
    }
    return DispenseResult.failure();
  }

  @Override
  public MapCodec<PlaceBlockDispenserBehavior> codec() {
    return CODEC;
  }
}
