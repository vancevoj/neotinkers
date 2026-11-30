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
            if (e.getMessage() != null && (e.getMessage().contains("Cannot register listeners for abstract class") || isModEventOnGameBus(e))) {
                // a listener takes a parent event Forge allowed (PlayerInteractEvent): each method on its own
                for (java.lang.reflect.Method m : eligible) {
                    addListener(bus, isClass ? null : target, m);
                }
                return;
            }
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
        if (bus == net.neoforged.neoforge.common.NeoForge.EVENT_BUS && net.neoforged.fml.event.IModBusEvent.class.isAssignableFrom(params[0])) {
            // a mod loading event listed on the game bus: Forge took it and never posted it there
            return;
        }
        for (Class<?> type : listenerTypes(params[0])) {
            bus.addListener(sub.priority(), sub.receiveCanceled(), (Class) type, consumer);
        }
    }

    private static final String MOD_EVENT_ON_GAME_BUS = "IModBusEvent events are not allowed on the common NeoForge bus";

    private static boolean isModEventOnGameBus(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t.getMessage() != null && t.getMessage().contains(MOD_EVENT_ON_GAME_BUS)) {
                return true;
            }
        }
        return false;
    }

    /*
     * Forge's IEventBus.addListener: its game bus took listeners for mod loading events (client setup, common setup...)
     * and never posted those there, so they never ran. NeoForge refuses them; the listener is dropped instead, as Forge
     * effectively did (Tinkers' Jewelry adds its common setup listener to the game bus).
     */

    public static <T extends Event> void addListener(IEventBus bus, java.util.function.Consumer<T> consumer) {
        try {
            bus.addListener(consumer);
        } catch (IllegalArgumentException e) {
            if (!isModEventOnGameBus(e)) {
                throw e;
            }
        }
    }

    public static <T extends Event> void addListener(IEventBus bus, net.neoforged.bus.api.EventPriority priority, java.util.function.Consumer<T> consumer) {
        try {
            bus.addListener(priority, consumer);
        } catch (IllegalArgumentException e) {
            if (!isModEventOnGameBus(e)) {
                throw e;
            }
        }
    }

    public static <T extends Event> void addListener(IEventBus bus, net.neoforged.bus.api.EventPriority priority, boolean receiveCanceled,
                                                     java.util.function.Consumer<T> consumer) {
        try {
            bus.addListener(priority, receiveCanceled, consumer);
        } catch (IllegalArgumentException e) {
            if (!isModEventOnGameBus(e)) {
                throw e;
            }
        }
    }

    public static <T extends Event> void addListener(IEventBus bus, net.neoforged.bus.api.EventPriority priority, boolean receiveCanceled,
                                                     Class<T> type, java.util.function.Consumer<T> consumer) {
        if (bus == net.neoforged.neoforge.common.NeoForge.EVENT_BUS && net.neoforged.fml.event.IModBusEvent.class.isAssignableFrom(type)) {
            return;
        }
        bus.addListener(priority, receiveCanceled, type, consumer);
    }

    private static volatile java.util.Map<String, java.util.List<String>> abstractEvents;

    /**
     * The event types a listener for this type receives: Forge let listeners take a parent event (PlayerInteractEvent)
     * and get every subclass; NeoForge refuses abstract event types, so such a listener is added for each concrete
     * subclass (NeoForge 21.1's, from abstract-events.txt). Subclasses that cannot load here (client events on a
     * dedicated server) are skipped.
     */
    static java.util.List<Class<?>> listenerTypes(Class<?> type) {
        if (!java.lang.reflect.Modifier.isAbstract(type.getModifiers())) {
            return java.util.List.of(type);
        }
        java.util.Map<String, java.util.List<String>> table = abstractEvents;
        if (table == null) {
            table = new java.util.HashMap<>();
            try (java.io.InputStream in = LegacyEvents.class.getResourceAsStream("abstract-events.txt")) {
                if (in != null) {
                    for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
                        String[] t = line.trim().split(" ");
                        if (t.length > 1 && !t[0].startsWith("#")) {
                            table.put(t[0], java.util.List.of(java.util.Arrays.copyOfRange(t, 1, t.length)));
                        }
                    }
                }
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            abstractEvents = table;
        }
        java.util.List<String> subclasses = table.get(type.getName());
        if (subclasses == null) {
            return java.util.List.of(type);
        }
        java.util.List<Class<?>> out = new java.util.ArrayList<>();
        for (String name : subclasses) {
            try {
                out.add(Class.forName(name, false, type.getClassLoader()));
            } catch (ClassNotFoundException | LinkageError | RuntimeException e) {
                // not on this side
            }
        }
        return out;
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
        if (event instanceof net.neoforged.neoforge.event.entity.player.BonemealEvent b && b.isCanceled() && b.isSuccessful()) {
            return EventResult.ALLOW;
        }
        return EventResult.DEFAULT;
    }

    /** {@code Event.setResult(Result)}. */
    public static void setResult(Event event, EventResult result) {
        if (event instanceof TinkerToolEvent tool) {
            tool.setResult(TinkerToolEvent.Result.valueOf(result.name()));
        }
        // Forge's BonemealEvent: ALLOW used the item and skipped the block's own growth; NeoForge expresses that as a
        // cancelled, successful event whose listener uses the item
        if (event instanceof net.neoforged.neoforge.event.entity.player.BonemealEvent b && result == EventResult.ALLOW && !(b.isCanceled() && b.isSuccessful())) {
            b.setSuccessful(true);
            b.setCanceled(true);
            if (!b.getLevel().isClientSide) {
                b.getStack().shrink(1);
            }
        }
    }

    /** {@code Event.hasResult()}. */
    public static boolean hasResult(Event event) {
        return event instanceof TinkerToolEvent || event instanceof net.neoforged.neoforge.event.entity.player.BonemealEvent;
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

    /**
     * Forge's automatic subscriber registration for a translated addon's {@code @Mod.EventBusSubscriber} class: the
     * class is loaded only on the dists it names, and its static {@code @SubscribeEvent} methods are registered, also when a
     * private helper names a class of a mod that is not installed (NeoForge's own registration fails on that class).
     */
    public static void subscribe(Class<?> anchor, String className, boolean modBus, int dists) {
        boolean client = net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
        if ((dists & (client ? 1 : 2)) == 0) {
            return;
        }
        Class<?> type;
        try {
            type = Class.forName(className, true, anchor.getClassLoader());
        } catch (ReflectiveOperationException | LinkageError e) {
            neotinkers.legacy.LegacyRuntime.LOG.warn("Event subscriber {} could not be loaded: {}", className, e.toString());
            return;
        }
        IEventBus mod = neotinkers.legacy.forge.fml.FMLJavaModLoadingContext.get().getModEventBus();
        // all declared methods, like NeoForge (package-private listeners such as the 1.20.1 MDK config class are
        // registered); when a helper names a class of a mod that is not installed, reading them fails, and then only
        // the public methods are read (Forge's rule), which leaves the private helpers alone
        java.lang.reflect.Method[] methods;
        try {
            methods = type.getDeclaredMethods();
        } catch (LinkageError e) {
            try {
                methods = type.getMethods();
            } catch (LinkageError e2) {
                neotinkers.legacy.LegacyRuntime.LOG.warn("Event subscriber {} names classes of mods that are not installed: {}", className, e2.toString());
                return;
            }
        }
        for (java.lang.reflect.Method m : methods) {
            if (java.lang.reflect.Modifier.isStatic(m.getModifiers()) && m.isAnnotationPresent(net.neoforged.bus.api.SubscribeEvent.class)
                    && m.getParameterCount() == 1) {
                // each listener goes to the bus its event belongs to, as NeoForge's own subscriber registration does
                // (some events moved between buses, and listing one under the other bus was harmless there)
                Class<?> event = m.getParameterTypes()[0];
                boolean modEvent = net.neoforged.fml.event.IModBusEvent.class.isAssignableFrom(event);
                if (modEvent && !modBus && event.getName().startsWith("net.neoforged.fml.event.")) {
                    // a mod loading event (client setup...) listed under the game bus: Forge's game bus took the listener
                    // and never posted the event there, so it never ran (MantleJS registers its setup class on both)
                    continue;
                }
                addListener(modEvent ? mod : net.neoforged.neoforge.common.NeoForge.EVENT_BUS, null, m);
            }
        }
    }

    /**
     * Forge's {@code addGenericListener(filter, listener)}: NeoForge has no generic events. The listener is registered for
     * its event class; for the runtime's {@code AttachCapabilitiesEvent} only events for the filter type reach it.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addGenericListener(IEventBus bus, Class<?> filter, net.neoforged.bus.api.EventPriority priority, boolean receiveCanceled,
                                          java.util.function.Consumer listener) {
        Class<?> type = net.jodah.typetools.TypeResolver.resolveRawArgument(java.util.function.Consumer.class, listener.getClass());
        if (type == null || type == net.jodah.typetools.TypeResolver.Unknown.class || !Event.class.isAssignableFrom(type)) {
            LegacyRuntime.LOG.warn("Generic event listener {} for {} has no resolvable event type; it is not registered", listener, filter);
            return;
        }
        java.util.function.Consumer wrapped = event -> {
            if (event instanceof neotinkers.legacy.forge.event.AttachCapabilitiesEvent<?> a && a.getGenericType() != filter) {
                return;
            }
            listener.accept(event);
        };
        bus.addListener(priority, receiveCanceled, (Class) type, wrapped);
    }

    public static void addGenericListener(IEventBus bus, Class<?> filter, java.util.function.Consumer<?> listener) {
        addGenericListener(bus, filter, net.neoforged.bus.api.EventPriority.NORMAL, false, listener);
    }

    public static void addGenericListener(IEventBus bus, Class<?> filter, net.neoforged.bus.api.EventPriority priority, java.util.function.Consumer<?> listener) {
        addGenericListener(bus, filter, priority, false, listener);
    }
}
