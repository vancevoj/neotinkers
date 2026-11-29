package neotinkers.legacy.forge.eventbus;

import neotinkers.legacy.LegacyRuntime;
import neotinkers.legacy.forge.eventbus.api.EventResult;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.IEventBus;
import slimeknights.tconstruct.library.events.TinkerToolEvent;

/**
 * Forge {@code Event} and {@code IEventBus} members NeoForge changed. {@code post} returned "was cancelled" on Forge
 * and returns the event on NeoForge. The generic event result is gone in NeoForge 21: events that still have a
 * three-way result (Tinkers' tool events) are mapped by name, for all others the result is {@link EventResult#DEFAULT}
 * and setting it does nothing, which is also what Forge did for events without {@code @HasResult}.
 */
public final class LegacyEvents {
    private static final String NO_LISTENERS = "has no @SubscribeEvent methods";
    private static volatile boolean loggedEmptyRegister;

    private LegacyEvents() {
    }

    /**
     * {@code IEventBus.register(Object)}: Forge ignored objects and classes without {@code @SubscribeEvent} methods,
     * NeoForge throws. Only that specific complaint is swallowed; every other registration error is rethrown.
     */
    public static void register(IEventBus bus, Object target) {
        // Forge (eventbus 6) registered only the static methods of a class and only the instance methods of an object,
        // silently skipping the others; NeoForge throws on such a mismatch. Mixed targets get their matching methods
        // one by one (any access, like NeoForge; the static methods of an object stay skipped, like Forge).
        boolean isClass = target instanceof Class<?>;
        Class<?> type = isClass ? (Class<?>) target : target.getClass();
        java.util.List<java.lang.reflect.Method> eligible = new java.util.ArrayList<>();
        boolean mismatch = false;
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                if (!m.isAnnotationPresent(net.neoforged.bus.api.SubscribeEvent.class)) {
                    continue;
                }
                if (java.lang.reflect.Modifier.isStatic(m.getModifiers()) == isClass) {
                    eligible.add(m);
                } else {
                    mismatch = true;
                }
            }
        }
        if (mismatch) {
            for (java.lang.reflect.Method m : eligible) {
                addListener(bus, isClass ? null : target, m);
            }
            return;
        }
        try {
            bus.register(target);
        } catch (IllegalArgumentException e) {
            if (e.getMessage() == null || !e.getMessage().contains(NO_LISTENERS)) {
                throw e;
            }
            if (!loggedEmptyRegister) {
                loggedEmptyRegister = true;
                LegacyRuntime.LOG.debug("Ignoring event bus registration without listeners (Forge allowed it): {}", target);
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void addListener(IEventBus bus, Object instance, java.lang.reflect.Method m) {
        Class<?>[] params = m.getParameterTypes();
        if (params.length != 1 || !Event.class.isAssignableFrom(params[0])) {
            throw new IllegalArgumentException("@SubscribeEvent method " + m + " must take exactly one event");
        }
        net.neoforged.bus.api.SubscribeEvent sub = m.getAnnotation(net.neoforged.bus.api.SubscribeEvent.class);
        java.lang.invoke.MethodHandle handle;
        try {
            m.setAccessible(true);
            handle = java.lang.invoke.MethodHandles.lookup().unreflect(m);
        } catch (IllegalAccessException | RuntimeException e) {
            throw new IllegalArgumentException("cannot reach @SubscribeEvent method " + m, e);
        }
        java.lang.invoke.MethodHandle bound = instance == null ? handle : handle.bindTo(instance);
        java.util.function.Consumer consumer = event -> {
            try {
                bound.invoke(event);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new RuntimeException(t);
            }
        };
        bus.addListener(sub.priority(), sub.receiveCanceled(), (Class) params[0], consumer);
    }

    /** {@code IEventBus.post(Event)}: true when the event was cancelled. */
    public static boolean post(IEventBus bus, Event event) {
        bus.post(event);
        return event instanceof ICancellableEvent c && c.isCanceled();
    }

    /** {@code Event.getResult()}. */
    public static EventResult getResult(Event event) {
        if (event instanceof TinkerToolEvent tool) {
            return EventResult.valueOf(tool.getResult().name());
        }
        return EventResult.DEFAULT;
    }

    /** {@code Event.setResult(Result)}. */
    public static void setResult(Event event, EventResult result) {
        if (event instanceof TinkerToolEvent tool) {
            tool.setResult(TinkerToolEvent.Result.valueOf(result.name()));
        }
    }

    /** {@code Event.hasResult()}. */
    public static boolean hasResult(Event event) {
        return event instanceof TinkerToolEvent;
    }

    /** {@code Event.isCancelable()}. */
    public static boolean isCancelable(Event event) {
        return event instanceof ICancellableEvent;
    }

    /** Forge's Event.isCanceled: false for events NeoForge cannot cancel */
    public static boolean isCanceled(Event event) {
        return event instanceof ICancellableEvent c && c.isCanceled();
    }

    /** Forge's Event.setCanceled: ignored for events NeoForge cannot cancel */
    public static void setCanceled(Event event, boolean canceled) {
        if (event instanceof ICancellableEvent c) {
            c.setCanceled(canceled);
        }
    }
}
