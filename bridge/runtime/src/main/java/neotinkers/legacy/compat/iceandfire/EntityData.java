package neotinkers.legacy.compat.iceandfire;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

/** Ice and Fire's {@code com.github.alexthe666.iceandfire.entity.props.EntityData} of one living entity. */
public class EntityData {
    public FrozenData frozenData;

    public EntityData() {
        this(null);
    }

    EntityData(LivingEntity entity) {
        this.frozenData = new FrozenData(entity);
    }

    /** Community Edition ticks its effects itself */
    public void tick(LivingEntity entity) {
    }

    /** Community Edition saves its effects itself */
    public CompoundTag serialize() {
        return new CompoundTag();
    }

    public void deserialize(CompoundTag tag) {
    }
}
