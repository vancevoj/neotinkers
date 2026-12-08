package slimeknights.tconstruct.fluids.fluids;

import net.minecraft.world.entity.LivingEntity;
import slimeknights.mantle.fluid.InvertedFluid;
import slimeknights.mantle.fluid.SimpleFlowingFluid;
import slimeknights.mantle.registration.FluidBuilder;
import slimeknights.tconstruct.common.TinkerTags;

/**
 * Slime fluid, which does not drown slimes so slimes and magma cubes can live in their own liquid.
 * Since 26.4 NeoForge has no fluid types, so this lives on the fluid, and vanilla made still and flowing one fluid.
 */
public class SlimeFluid extends SimpleFlowingFluid {
  public SlimeFluid(FluidBuilder<?> builder) {
    super(builder);
  }

  @Override
  public boolean canDrownIn(LivingEntity entity) {
    return !entity.is(TinkerTags.EntityTypes.SLIMES);
  }

  /** Slime fluid that rises instead of falling, used by ichor */
  public static class Inverted extends InvertedFluid {
    public Inverted(FluidBuilder<?> builder) {
      super(builder);
    }

    @Override
    public boolean canDrownIn(LivingEntity entity) {
      return !entity.is(TinkerTags.EntityTypes.SLIMES);
    }
  }
}
