package slimeknights.tconstruct.tools.logic;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import slimeknights.tconstruct.library.utils.DispenseHelper;
import slimeknights.tconstruct.tools.entity.ModifiableArrow;

/**
 * Dispenser behavior for a modifiable arrow item, shoots the arrow with power 1.1 and inaccuracy 6 like the old projectile behavior.
 * Since 26.4 dispense behaviors are data driven, see {@link slimeknights.tconstruct.common.TinkerDispenseBehaviors}.
 */
public class ModifiableArrowDispenserBehavior implements DispenseBehavior {
  public static final ModifiableArrowDispenserBehavior INSTANCE = new ModifiableArrowDispenserBehavior();
  public static final MapCodec<ModifiableArrowDispenserBehavior> CODEC = MapCodec.unit(INSTANCE);

  private ModifiableArrowDispenserBehavior() {}

  @Override
  public DispenseResult execute(BlockSource source, ItemStack stack) {
    Level level = source.level();
    Position position = DispenserBlock.getDispensePosition(source);
    Direction direction = source.state().getValue(DispenserBlock.FACING);
    ModifiableArrow arrow = new ModifiableArrow(level, position.x(), position.y(), position.z());
    arrow.onCreate(stack, null);
    arrow.pickup = Pickup.ALLOWED;
    arrow.shoot(direction.getStepX(), direction.getStepY() + 0.1F, direction.getStepZ(), 1.1F, 6.0F);
    level.addFreshEntity(arrow);
    stack.shrink(1);
    return DispenseResult.success(stack);
  }

  @Override
  public void playSuccessSound(BlockSource source) {
    DispenseHelper.playLaunchSound(source);
  }

  @Override
  public MapCodec<ModifiableArrowDispenserBehavior> codec() {
    return CODEC;
  }
}
