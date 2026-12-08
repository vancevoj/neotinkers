package slimeknights.tconstruct.tools.logic;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.library.tools.stat.ToolStats;
import slimeknights.tconstruct.tools.entity.ThrownShuriken;

/** Dispenser behavior for a modifiable shuriken item. Since 26.4 dispense behaviors are data driven, see {@link slimeknights.tconstruct.common.TinkerDispenseBehaviors}. */
public class ModifiableShurikenDispenserBehavior implements DispenseBehavior {
  public static final ModifiableShurikenDispenserBehavior INSTANCE = new ModifiableShurikenDispenserBehavior();
  public static final MapCodec<ModifiableShurikenDispenserBehavior> CODEC = MapCodec.unit(INSTANCE);

  private ModifiableShurikenDispenserBehavior() {}

  @Override
  public DispenseResult execute(BlockSource source, ItemStack stack) {
    Level level = source.level();
    Position position = DispenserBlock.getDispensePosition(source);
    Direction direction = source.state().getValue(DispenserBlock.FACING);
    ThrownShuriken shuriken = new ThrownShuriken(level, position.x(), position.y(), position.z());
    IToolStackView tool = shuriken.onCreate(stack, null);
    shuriken.shoot(direction.getStepX(), direction.getStepY() + 0.1F, direction.getStepZ(), tool.getStats().get(ToolStats.VELOCITY), 6);
    level.addFreshEntity(shuriken);
    stack.shrink(1);
    return DispenseResult.success(stack);
  }

  @Override
  public MapCodec<ModifiableShurikenDispenserBehavior> codec() {
    return CODEC;
  }
}
