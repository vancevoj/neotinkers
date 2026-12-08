package slimeknights.tconstruct.gadgets.entity;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PostSpawnProcessor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import slimeknights.tconstruct.gadgets.TinkerGadgets;
import slimeknights.tconstruct.gadgets.entity.FancyArmorStandEntity.StandType;
import slimeknights.tconstruct.gadgets.item.FancyArmorStandItem;

/**
 * Dispenser behavior for fancy armor stand. Based on vanilla armor stand dispenser behavior.
 * Since 26.4 dispense behaviors are data driven, so the stand type comes from the item, see {@link slimeknights.tconstruct.common.TinkerDispenseBehaviors}.
 */
public class DispenseFancyArmorStand implements DispenseBehavior {
  public static final DispenseFancyArmorStand INSTANCE = new DispenseFancyArmorStand();
  public static final MapCodec<DispenseFancyArmorStand> CODEC = MapCodec.unit(INSTANCE);

  private DispenseFancyArmorStand() {}

  @Override
  public DispenseResult execute(BlockSource source, ItemStack stack) {
    if (!(stack.getItem() instanceof FancyArmorStandItem item)) {
      return DispenseResult.failure();
    }
    Direction direction = source.state().getValue(DispenserBlock.FACING);
    BlockPos blockpos = source.pos().relative(direction);
    ServerLevel server = source.level();
    PostSpawnProcessor<FancyArmorStandEntity> consumer = EntityType.appendDefaultStackConfig(stand -> stand.setYRot(direction.toYRot()), server, stack, null);
    FancyArmorStandEntity stand = TinkerGadgets.armorStandEntity.get().spawn(server, consumer, blockpos, EntitySpawnReason.DISPENSER, false, false);
    if (stand != null) {
      stack.shrink(1);
      item.getType().onPlace(stand);
    }
    return DispenseResult.success(stack);
  }

  @Override
  public MapCodec<DispenseFancyArmorStand> codec() {
    return CODEC;
  }
}
