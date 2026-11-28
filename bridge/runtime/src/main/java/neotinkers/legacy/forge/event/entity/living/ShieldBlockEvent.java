package neotinkers.legacy.forge.event.entity.living;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * Forge's {@code ShieldBlockEvent}: a shield is blocking damage. NeoForge's {@code LivingShieldBlockEvent} also fires
 * for hits that are not blocked, so the runtime posts this event only when the hit is blocked, and copies the blocked
 * damage, the shield damage flag and cancellation (= not blocked) back.
 */
public class ShieldBlockEvent extends LivingEvent implements ICancellableEvent {
    private final DamageSource source;
    private final float originalBlocked;
    private float blocked;
    private boolean shieldTakesDamage = true;

    public ShieldBlockEvent(LivingEntity blocker, DamageSource source, float blocked) {
        super(blocker);
        this.source = source;
        this.originalBlocked = blocked;
        this.blocked = blocked;
    }

    public DamageSource getDamageSource() {
        return source;
    }

    public float getOriginalBlockedDamage() {
        return originalBlocked;
    }

    public float getBlockedDamage() {
        return blocked;
    }

    /** Clamped to [0, original blocked damage] like Forge. */
    public void setBlockedDamage(float blocked) {
        this.blocked = Math.max(0, Math.min(blocked, originalBlocked));
    }

    public boolean shieldTakesDamage() {
        return shieldTakesDamage;
    }

    public void setShieldTakesDamage(boolean shieldTakesDamage) {
        this.shieldTakesDamage = shieldTakesDamage;
    }
}
