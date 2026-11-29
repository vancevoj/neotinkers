package neotinkers.legacy.mc;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;

/**
 * A translated 1.20.1 entity that overrode {@code LivingEntity.getDimensions}, final in 1.21.1. The override is renamed to
 * this method and {@code LivingEntity.getDimensions} returns it instead of its own body, as on Forge.
 */
public interface LegacyEntityDimensions {
    EntityDimensions neotinkers$getDimensions(Pose pose);
}
