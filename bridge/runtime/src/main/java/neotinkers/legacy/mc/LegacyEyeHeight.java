package neotinkers.legacy.mc;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;

/**
 * A translated 1.20.1 entity that overrode {@code getStandingEyeHeight(pose, dimensions)}; 1.21.1 keeps the eye height in the
 * dimensions. The override is renamed to this method and its answer becomes the eye height of the entity's dimensions.
 */
public interface LegacyEyeHeight {
    float neotinkers$getStandingEyeHeight(Pose pose, EntityDimensions dimensions);
}
