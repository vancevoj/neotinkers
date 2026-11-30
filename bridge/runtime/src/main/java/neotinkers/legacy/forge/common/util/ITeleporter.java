package neotinkers.legacy.forge.common.util;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;

import java.util.function.Function;

/**
 * Forge's {@code ITeleporter}. NeoForge 21.1 moves entities between dimensions with a {@link DimensionTransition}; a
 * legacy {@code changeDimension(level, teleporter)} override gets the transition wrapped in this, and passes it back on.
 */
public interface ITeleporter {
    default Entity placeEntity(Entity entity, ServerLevel currentWorld, ServerLevel destWorld, float yaw, Function<Boolean, Entity> repositionEntity) {
        return repositionEntity.apply(true);
    }

    default boolean isVanilla() {
        return false;
    }

    /** The transition this stands for; null for a teleporter an addon made itself */
    default DimensionTransition neotinkers$transition() {
        return null;
    }

    /** A transition seen as a 1.20.1 teleporter */
    record Of(DimensionTransition transition) implements ITeleporter {
        @Override
        public DimensionTransition neotinkers$transition() {
            return transition;
        }

        @Override
        public boolean isVanilla() {
            return true;
        }
    }
}
