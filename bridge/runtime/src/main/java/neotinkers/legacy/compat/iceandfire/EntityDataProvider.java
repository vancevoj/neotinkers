package neotinkers.legacy.compat.iceandfire;

import neotinkers.legacy.forge.common.util.LazyOptional;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Ice and Fire's {@code com.github.alexthe666.iceandfire.entity.props.EntityDataProvider}: the per entity data
 * capability every living entity had. Community Edition keeps that state in its own effects, so the data handed out here
 * reads and writes them (see {@link FrozenData}).
 */
public class EntityDataProvider {
    public EntityDataProvider() {
    }

    /** {@code EntityDataProvider.getCapability(entity)}: the data of a living entity, empty for anything else */
    public static LazyOptional<EntityData> getCapability(Entity entity) {
        if (entity instanceof LivingEntity living) {
            return LazyOptional.of(() -> new EntityData(living));
        }
        return LazyOptional.empty();
    }

    /** Ice and Fire dropped its cached data of a removed entity; nothing is cached here */
    public static void removeCachedEntry(Entity entity) {
    }
}
