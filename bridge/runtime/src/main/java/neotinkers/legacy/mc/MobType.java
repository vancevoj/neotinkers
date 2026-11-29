package neotinkers.legacy.mc;

import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.LivingEntity;

/**
 * Minecraft 1.20.1's {@code MobType}. 1.21.1 replaced it with entity type tags (undead, arthropod, illager, aquatic);
 * {@link #of} reads those tags, so mods that tag their mobs get the right type.
 */
public final class MobType {
    public static final MobType UNDEFINED = new MobType();
    public static final MobType UNDEAD = new MobType();
    public static final MobType ARTHROPOD = new MobType();
    public static final MobType ILLAGER = new MobType();
    public static final MobType WATER = new MobType();

    private MobType() {
    }

    /** 1.20.1 {@code LivingEntity.getMobType()} */
    public static MobType of(LivingEntity entity) {
        if (entity.getType().is(EntityTypeTags.UNDEAD)) {
            return UNDEAD;
        }
        if (entity.getType().is(EntityTypeTags.ARTHROPOD)) {
            return ARTHROPOD;
        }
        if (entity.getType().is(EntityTypeTags.ILLAGER)) {
            return ILLAGER;
        }
        if (entity.getType().is(EntityTypeTags.AQUATIC)) {
            return WATER;
        }
        return UNDEFINED;
    }
}
