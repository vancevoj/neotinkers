package neotinkers.legacy.forge.event.pump;

import neotinkers.legacy.forge.event.TickEvent;
import neotinkers.legacy.forge.event.TickEvent.Phase;
import neotinkers.legacy.forge.event.entity.living.LivingAttackEvent;
import neotinkers.legacy.forge.event.entity.living.LivingDamageEvent;
import neotinkers.legacy.forge.event.entity.living.LivingHurtEvent;
import neotinkers.legacy.forge.event.entity.living.LivingTickEvent;
import neotinkers.legacy.forge.event.entity.living.ShieldBlockEvent;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Event pumps for the Forge events NeoForge removed or reshaped: each listens to the NeoForge event and posts the
 * Forge-shaped legacy event on {@link NeoForge#EVENT_BUS}, where translated addon listeners receive it, then copies
 * the listeners' changes (amounts, cancellation) back to the NeoForge event.
 */
public final class LegacyEventPumps {
    private LegacyEventPumps() {
    }

    public static void register() {
        IEventBus bus = NeoForge.EVENT_BUS;

        // TickEvent: Pre is Phase.START, Post is Phase.END
        bus.addListener(EventPriority.NORMAL, false, PlayerTickEvent.Pre.class,
                e -> bus.post(new TickEvent.PlayerTickEvent(Phase.START, e.getEntity())));
        bus.addListener(EventPriority.NORMAL, false, PlayerTickEvent.Post.class,
                e -> bus.post(new TickEvent.PlayerTickEvent(Phase.END, e.getEntity())));
        bus.addListener(EventPriority.NORMAL, false, ServerTickEvent.Pre.class,
                e -> bus.post(new TickEvent.ServerTickEvent(Phase.START, e::hasTime, e.getServer())));
        bus.addListener(EventPriority.NORMAL, false, ServerTickEvent.Post.class,
                e -> bus.post(new TickEvent.ServerTickEvent(Phase.END, e::hasTime, e.getServer())));
        bus.addListener(EventPriority.NORMAL, false, LevelTickEvent.Pre.class,
                e -> bus.post(new TickEvent.LevelTickEvent(side(e.getLevel().isClientSide()), Phase.START, e.getLevel(), e::hasTime)));
        bus.addListener(EventPriority.NORMAL, false, LevelTickEvent.Post.class,
                e -> bus.post(new TickEvent.LevelTickEvent(side(e.getLevel().isClientSide()), Phase.END, e.getLevel(), e::hasTime)));

        // PlayerSleepInBedEvent from CanPlayerSleepEvent: a problem a listener sets is the sleep problem
        bus.addListener(EventPriority.NORMAL, false, net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent.class, e -> {
            neotinkers.legacy.forge.event.entity.player.PlayerSleepInBedEvent legacy =
                    bus.post(new neotinkers.legacy.forge.event.entity.player.PlayerSleepInBedEvent(e.getEntity(), e.getPos()));
            if (legacy.getResultStatus() != null) {
                e.setProblem(legacy.getResultStatus());
            }
        });
        // EntityItemPickupEvent from ItemEntityPickupEvent.Pre: cancelled stops the pickup, ALLOW forces it
        bus.addListener(EventPriority.NORMAL, false, net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre.class, e -> {
            neotinkers.legacy.forge.event.entity.player.EntityItemPickupEvent legacy =
                    bus.post(new neotinkers.legacy.forge.event.entity.player.EntityItemPickupEvent(e.getPlayer(), e.getItemEntity()));
            if (legacy.isCanceled()) {
                e.setCanPickup(net.neoforged.neoforge.common.util.TriState.FALSE);
            } else if (neotinkers.legacy.forge.eventbus.LegacyEvents.getResult(legacy) == neotinkers.legacy.forge.eventbus.api.EventResult.ALLOW) {
                e.setCanPickup(net.neoforged.neoforge.common.util.TriState.TRUE);
            }
        });

        // recipes decoded by 1.20.1 serializers get their real ids once the recipe manager has loaded (start and /reload)
        bus.addListener(EventPriority.NORMAL, false, net.neoforged.neoforge.event.server.ServerStartedEvent.class,
                e -> neotinkers.legacy.mc.LegacyRecipeCodecs.fixIds(e.getServer().getRecipeManager()));
        bus.addListener(EventPriority.NORMAL, false, net.neoforged.neoforge.event.OnDatapackSyncEvent.class, e -> {
            if (e.getPlayer() == null) {
                neotinkers.legacy.mc.LegacyRecipeCodecs.fixIds(e.getPlayerList().getServer().getRecipeManager());
            }
        });

        // LivingAttackEvent first (Forge fired it at the start of hurt, before LivingHurtEvent): cancelling stops the damage
        bus.addListener(EventPriority.HIGH, false, LivingIncomingDamageEvent.class, e -> {
            if (bus.post(new LivingAttackEvent(e.getEntity(), e.getSource(), e.getAmount())).isCanceled()) {
                e.setCanceled(true);
            }
        });

        // Forge's LivingDamageEvent from LivingDamageEvent.Pre: the final damage after armor and absorption
        bus.addListener(EventPriority.NORMAL, false, net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre.class, e -> {
            LivingDamageEvent legacy = bus.post(new LivingDamageEvent(e.getEntity(), e.getSource(), e.getNewDamage()));
            if (legacy.isCanceled()) {
                e.setNewDamage(0);
            } else if (legacy.getAmount() != e.getNewDamage()) {
                e.setNewDamage(legacy.getAmount());
            }
        });

        // LivingHurtEvent from LivingIncomingDamageEvent: not posted when another listener already cancelled the damage
        bus.addListener(EventPriority.NORMAL, false, LivingIncomingDamageEvent.class, e -> {
            LivingHurtEvent legacy = bus.post(new LivingHurtEvent(e.getEntity(), e.getSource(), e.getAmount()));
            if (legacy.isCanceled()) {
                e.setCanceled(true);
            } else if (legacy.getAmount() != e.getAmount()) {
                e.setAmount(legacy.getAmount());
            }
        });

        // LivingTickEvent from EntityTickEvent.Pre, living entities only; cancelling skips the tick
        bus.addListener(EventPriority.NORMAL, false, EntityTickEvent.Pre.class, e -> {
            if (e.getEntity() instanceof LivingEntity living && bus.post(new LivingTickEvent(living)).isCanceled()) {
                e.setCanceled(true);
            }
        });

        // ShieldBlockEvent: only for hits the shield actually blocks (decided by earlier listeners, hence LOW)
        bus.addListener(EventPriority.LOW, false, LivingShieldBlockEvent.class, e -> {
            if (!e.getBlocked()) {
                return;
            }
            ShieldBlockEvent legacy = bus.post(new ShieldBlockEvent(e.getEntity(), e.getDamageSource(), e.getBlockedDamage()));
            if (legacy.isCanceled()) {
                e.setBlocked(false);
                return;
            }
            e.setBlockedDamage(legacy.getBlockedDamage());
            if (!legacy.shieldTakesDamage()) {
                e.setShieldDamage(0);
            }
        });
    }

    private static LogicalSide side(boolean client) {
        return client ? LogicalSide.CLIENT : LogicalSide.SERVER;
    }
}
