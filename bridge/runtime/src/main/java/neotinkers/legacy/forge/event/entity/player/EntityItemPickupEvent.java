package neotinkers.legacy.forge.event.entity.player;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Forge's {@code EntityItemPickupEvent}: a player touches an item entity, before picking it up. NeoForge replaced it
 * with {@code ItemEntityPickupEvent.Pre}; the runtime posts this from that one. Cancelling stops the pickup and an ALLOW
 * result forces it, as on Forge.
 */
public class EntityItemPickupEvent extends PlayerEvent implements ICancellableEvent {
    private final ItemEntity item;

    public EntityItemPickupEvent(Player player, ItemEntity item) {
        super(player);
        this.item = item;
    }

    public ItemEntity getItem() {
        return item;
    }
}
