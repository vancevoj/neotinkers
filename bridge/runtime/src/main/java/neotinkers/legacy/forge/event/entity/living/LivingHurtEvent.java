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

    /**
     * The legacy event for a NeoForge one, for code that receives the NeoForge event where 1.20.1 code expected this one
     * (a mixin into Neo Tinkers' damage handler): the amount and cancelling go to the NeoForge event.
     */
    public static LivingHurtEvent of(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        return new View(event);
    }

    private static final class View extends LivingHurtEvent {
        private final net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event;

        View(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
            super(event.getEntity(), event.getSource(), event.getAmount());
            this.event = event;
        }

        @Override
        public float getAmount() {
            return event.getAmount();
        }

        @Override
        public void setAmount(float amount) {
            event.setAmount(amount);
        }

        @Override
        public void setCanceled(boolean canceled) {
            event.setCanceled(canceled);
        }

        @Override
        public boolean isCanceled() {
            return event.isCanceled();
        }
    }
}
