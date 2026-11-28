package neotinkers.legacy.forge.event.entity.living;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * Forge's {@code LivingEvent.LivingTickEvent}: a living entity is about to tick, on both sides. NeoForge has only the
 * general {@code EntityTickEvent.Pre}; the runtime posts this event from it for living entities and skips the tick
 * when a listener cancels it, as Forge did.
 */
public class LivingTickEvent extends LivingEvent implements ICancellableEvent {
    public LivingTickEvent(LivingEntity entity) {
        super(entity);
    }
}
