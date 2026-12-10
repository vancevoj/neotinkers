package neotinkers.legacy.tinkers;

import net.minecraft.core.Position;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import slimeknights.tconstruct.tools.entity.ModifiableArrow;

/**
 * The projectile a dispenser shoots for a Tinkers arrow. On 1.20.1 this was {@code ModifiableArrowDispenserBehavior.getProjectile},
 * where addons swapped in their own arrows (Tinkers' Thinking's seeking arrow); 1.21.1 builds the arrow inside {@code execute()}.
 * The {@code mixinmove} rule points such injections here, and the runtime's dispenser mixin asks this class for the arrow.
 */
public class LegacyArrowDispense {
    public static final LegacyArrowDispense INSTANCE = new LegacyArrowDispense();

    /** The arrow Neo Tinkers' builds, unless an addon injection returns another projectile */
    public Projectile getProjectile(Level level, Position position, ItemStack stack) {
        ModifiableArrow arrow = new ModifiableArrow(level, position.x(), position.y(), position.z());
        arrow.onCreate(stack, null);
        arrow.pickup = AbstractArrow.Pickup.ALLOWED;
        return arrow;
    }
}
