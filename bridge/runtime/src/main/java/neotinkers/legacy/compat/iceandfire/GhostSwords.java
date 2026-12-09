package neotinkers.legacy.compat.iceandfire;

import com.iafenvoy.iceandfire.entity.GhostSwordEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Ice and Fire's ghost sword ({@code EntityGhostSword}, {@code IafEntityRegistry.GHOST_SWORD}) on Community Edition,
 * which registers it under the same id (TCIntegrations' Phantasmal modifier). Kept apart from {@link IceAndFireCE}
 * because it names a Community Edition class.
 */
public final class GhostSwords {
    private static final DeferredHolder<EntityType<?>, EntityType<?>> GHOST_SWORD = DeferredHolder.create(Registries.ENTITY_TYPE,
            IceAndFireCE.id("ghost_sword"));

    private GhostSwords() {
    }

    /** {@code IafEntityRegistry.GHOST_SWORD} */
    public static DeferredHolder<EntityType<?>, EntityType<?>> type() {
        return GHOST_SWORD;
    }

    /**
     * {@code new EntityGhostSword(type, level, shooter, damage)}: Community Edition's ghost sword also takes the weapon it
     * was summoned with, the shooter's main hand item (what Community Edition's own ghost swords pass).
     */
    public static GhostSwordEntity create(EntityType<?> type, Level level, LivingEntity shooter, double damage) {
        return new GhostSwordEntity(type, level, shooter, damage, shooter.getMainHandItem());
    }
}
