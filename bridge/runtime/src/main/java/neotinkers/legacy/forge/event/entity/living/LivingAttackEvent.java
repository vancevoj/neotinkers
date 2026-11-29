package neotinkers.legacy.forge.event.entity.living;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * Forge's {@code LivingAttackEvent}: an entity is about to be attacked, first thing in {@code hurt}. Cancelling it stops
 * the damage. NeoForge folded it into {@code LivingIncomingDamageEvent}; the runtime posts this event from that one,
 * before {@link LivingHurtEvent} as on Forge. Server side only.
 */
public class LivingAttackEvent extends LivingEvent implements ICancellableEvent {
    private final DamageSource source;
    private final float amount;

    public LivingAttackEvent(LivingEntity entity, DamageSource source, float amount) {
        super(entity);
        this.source = source;
        this.amount = amount;
    }

    public DamageSource getSource() {
        return source;
    }

    public float getAmount() {
        return amount;
    }
}
