package neotinkers.legacy.forge.event.entity.living;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * Forge's {@code LivingDamageEvent}: the damage after armor, enchantments and absorption, just before it is applied.
 * The amount can be changed, and cancelling it applies no damage. The runtime posts it from NeoForge's
 * {@code LivingDamageEvent.Pre} and writes the amount back (zero when cancelled). Server side only.
 */
public class LivingDamageEvent extends LivingEvent implements ICancellableEvent {
    private final DamageSource source;
    private float amount;

    public LivingDamageEvent(LivingEntity entity, DamageSource source, float amount) {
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
