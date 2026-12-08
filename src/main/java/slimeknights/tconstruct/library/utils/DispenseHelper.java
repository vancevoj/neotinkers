package slimeknights.tconstruct.library.utils;

import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.phys.Vec3;

/** Helpers for dispense behaviors, since 26.4 they are data driven and the old base classes are gone */
public final class DispenseHelper {
  private DispenseHelper() {}

  /** Plays the projectile launch sound, same as vanilla projectiles. Replaces the removed projectile launch level event. */
  public static void playLaunchSound(BlockSource source) {
    Direction direction = source.state().getValueOrElse(DispenserBlock.FACING, Direction.UP);
    Vec3 pos = Vec3.atCenterOf(source.pos()).relative(direction, 0.5);
    source.level().playSound(null, pos.x(), pos.y(), pos.z(), SoundEvents.DISPENSER_LAUNCH, SoundSource.BLOCKS, 1.0f, 1.2f);
  }
}
