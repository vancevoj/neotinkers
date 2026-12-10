package neotinkers.legacy.compat.epicfight;

import neotinkers.legacy.LegacyRuntime;
import yesman.epicfight.api.event.EntityEventListener;
import yesman.epicfight.api.event.EpicFightEventHooks;
import yesman.epicfight.api.event.EventHook;
import yesman.epicfight.api.event.IdentifierProvider;
import yesman.epicfight.api.event.LivingEntityPatchEvent;
import yesman.epicfight.api.event.types.entity.TakeDamageEvent;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Epic Fight 20.x's {@code PlayerEventListener} on top of 21.17's entity event listener: a listener added with a UUID is
 * registered on the matching 21.17 hook, owned by an identifier made from that UUID, and removed by it. Event types without
 * a 21.17 hook here are ignored with one warning each.
 */
public final class LegacyPlayerEventListener {
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private final PlayerPatch<?> patch;

    private LegacyPlayerEventListener(PlayerPatch<?> patch) {
        this.patch = patch;
    }

    /** {@code playerPatch.getEventListener()} */
    public static LegacyPlayerEventListener of(PlayerPatch<?> patch) {
        return new LegacyPlayerEventListener(patch);
    }

    /** {@code TakeDamageEvent.Attack.getPlayerPatch()}: the event is 21.17's TakeDamageEvent.Income */
    public static PlayerPatch<?> playerPatch(TakeDamageEvent.Income event) {
        return (PlayerPatch<?>) event.getEntityPatch();
    }

    /** {@code TakeDamageEvent.Attack.setCanceled(canceled)}: 21.17 events are canceled once and for all */
    public static void setCanceled(TakeDamageEvent.Income event, boolean canceled) {
        if (canceled) {
            event.cancel();
        }
    }

    private static IdentifierProvider owner(UUID uuid) {
        return IdentifierProvider.constant("neotinkers_legacy:" + uuid);
    }

    public <T> void addEventListener(EventType<T> type, UUID uuid, Consumer<T> listener) {
        addEventListener(type, uuid, listener, 0);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T> void addEventListener(EventType<T> type, UUID uuid, Consumer<T> listener, int priority) {
        if (type.hook == null) {
            if (WARNED.add(type.name)) {
                LegacyRuntime.LOG.warn("Neo Tinkers' legacy runtime: Epic Fight 21.17 has no player event like {}, a listener for it does nothing", type.name);
            }
            return;
        }
        EntityEventListener events = patch.getEventListener();
        events.registerEvent((EventHook) type.hook, event -> listener.accept((T) event), owner(uuid), priority);
    }

    public void removeListener(EventType<?> type, UUID uuid) {
        removeListener(type, uuid, 0);
    }

    public void removeListener(EventType<?> type, UUID uuid, int priority) {
        if (type.hook != null) {
            patch.getEventListener().removeListenersBelongTo(owner(uuid));
        }
    }

    /** {@code triggerEvents(type, event)}: only Epic Fight itself fires events on 21.17 */
    public boolean triggerEvents(EventType<?> type, yesman.epicfight.api.event.Event event) {
        return false;
    }

    /** 1.20.1 player events with no counterpart here; nothing creates them */
    public abstract static class UnsupportedEvent {
        private UnsupportedEvent() {
        }

        public PlayerPatch<?> getPlayerPatch() {
            throw new UnsupportedOperationException();
        }

        public void sneakingTick(boolean sneaking, float speed) {
            throw new UnsupportedOperationException();
        }

        public yesman.epicfight.api.client.input.PlayerInputState getInputState() {
            throw new UnsupportedOperationException();
        }
    }

    /** Events of 1.20.1 player listeners, with the 21.17 hook each maps to (null: none) */
    public static final class EventType<T> {
        public static final EventType<TakeDamageEvent.Income> TAKE_DAMAGE_EVENT_ATTACK = new EventType<>("TAKE_DAMAGE_EVENT_ATTACK", EpicFightEventHooks.Entity.TAKE_DAMAGE_INCOME);
        public static final EventType<Object> MOVEMENT_INPUT_EVENT = new EventType<>("MOVEMENT_INPUT_EVENT", null);
        public static final EventType<Object> SKILL_CAST_EVENT = new EventType<>("SKILL_CAST_EVENT", null);

        final String name;
        final EventHook<? extends LivingEntityPatchEvent> hook;

        private EventType(String name, EventHook<? extends LivingEntityPatchEvent> hook) {
            this.name = name;
            this.hook = hook;
        }
    }
}
