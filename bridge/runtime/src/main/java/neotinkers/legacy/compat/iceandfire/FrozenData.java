package neotinkers.legacy.compat.iceandfire;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

/**
 * Ice and Fire's {@code com.github.alexthe666.iceandfire.entity.props.FrozenData}. Ice and Fire froze an entity through
 * this data; Community Edition does it with its Frozen effect, so freezing applies that effect and the fields show the
 * effect's state when the data was handed out.
 */
public class FrozenData {
    public int frozenTicks;
    public boolean isFrozen;

    public FrozenData() {
        this(null);
    }

    FrozenData(LivingEntity entity) {
        this.frozenTicks = IceAndFireCE.frozenTicks(entity);
        this.isFrozen = frozenTicks > 0;
    }

    /** Community Edition's effect ticks itself (holds the entity, thaws it at the end) */
    public void tickFrozen(LivingEntity entity) {
    }

    /** Freezes the entity for the given ticks, as Ice and Fire's ice dragonsteel and ice dragon breath do */
    public void setFrozen(LivingEntity target, int duration) {
        IceAndFireCE.freeze(target, duration);
        this.frozenTicks = duration;
        this.isFrozen = true;
    }

    /** Community Edition saves its effects itself */
    public void serialize(CompoundTag tag) {
    }

    public void deserialize(CompoundTag tag) {
    }

    /** Community Edition syncs its effects itself */
    public boolean doesClientNeedUpdate() {
        return false;
    }
}
