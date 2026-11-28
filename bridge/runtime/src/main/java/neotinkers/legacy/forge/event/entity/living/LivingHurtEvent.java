package neotinkers.legacy.forge.event.entity.living;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * Forge's {@code LivingHurtEvent}: an entity is about to take damage, before armor and absorption. NeoForge replaced
 * it with {@code LivingIncomingDamageEvent}; the runtime posts this event from that one, then writes the amount back
 * and cancels the damage when a listener cancelled this event. Server side only, as on Forge.
 */
public class LivingHurtEvent extends LivingEvent implements ICancellableEvent {
    private final DamageSource source;
    private float amount;

    public LivingHurtEvent(LivingEntity entity, DamageSource source, float amount) {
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

    public void setAmount(float amount) {
        this.amount = amount;
    }
}
