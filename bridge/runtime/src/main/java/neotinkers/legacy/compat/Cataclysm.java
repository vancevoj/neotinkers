package neotinkers.legacy.compat;

import com.github.L_Ender.cataclysm.entity.projectile.Sandstorm_Projectile;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * L_Ender's Cataclysm changes between its 1.20.1 and 1.21.1 versions. Only reached from an addon's Cataclysm
 * integration, which runs when Cataclysm is installed (Tinkers' Compatibility).
 */
public final class Cataclysm {
    private Cataclysm() {
    }

    /**
     * {@code new Sandstorm_Projectile(shooter, x, y, z, level, damage)}: 1.21.1 takes the movement as one vector, both
     * build the projectile at the shooter moving along (x, y, z).
     */
    public static Sandstorm_Projectile sandstorm(LivingEntity shooter, double x, double y, double z, Level level, float damage) {
        return new Sandstorm_Projectile(level, shooter, new Vec3(x, y, z), damage);
    }
}
