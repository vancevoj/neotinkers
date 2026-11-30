package neotinkers.legacy.compat.kubejs;

import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Set;

/** KubeJS 6 members whose shape changed in KubeJS 7, reached by reflection. */
public final class LegacyKubeJS {
    private static final Set<Object> PENDING_GROUPS = new LinkedHashSet<>();
    private static final Set<Object> REGISTERED_GROUPS = new java.util.HashSet<>();

    private LegacyKubeJS() {
    }

    /** KubeJS 6 {@code KubeJS.appendModId(id)}: ids without a namespace are KubeJS's */
    public static String appendModId(String id) {
        return id.indexOf(':') == -1 ? "kubejs:" + id : id;
    }

    /** KubeJS 6 {@code EventGroup.register()}: handed to KubeJS 7 when it asks plugins for their event groups */
    public static void registerGroup(Object group) {
        synchronized (PENDING_GROUPS) {
            if (!REGISTERED_GROUPS.contains(group)) {
                PENDING_GROUPS.add(group);
            }
        }
    }

    static void registerPendingGroups(dev.latvian.mods.kubejs.event.EventGroupRegistry registry) {
        Set<Object> groups;
        synchronized (PENDING_GROUPS) {
            groups = new LinkedHashSet<>(PENDING_GROUPS);
            PENDING_GROUPS.clear();
            REGISTERED_GROUPS.addAll(groups);
        }
        for (Object g : groups) {
            registry.register((dev.latvian.mods.kubejs.event.EventGroup) g);
        }
    }

    /** KubeJS 6 {@code EventHandler.post(EventJS)}: KubeJS 7 posts a KubeEvent */
    public static dev.latvian.mods.kubejs.event.EventResult post(Object handler, Object event) {
        try {
            ClassLoader loader = handler.getClass().getClassLoader();
            Class<?> kubeEvent = Class.forName("dev.latvian.mods.kubejs.event.KubeEvent", false, loader);
            Method post = Class.forName("dev.latvian.mods.kubejs.event.EventHandler", false, loader).getMethod("post", kubeEvent);
            return (dev.latvian.mods.kubejs.event.EventResult) post.invoke(handler, event);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("KubeJS event handler has no post(KubeEvent)", e);
        }
    }

    /** KubeJS 6 {@code ScriptManager.loadJavaClass(name, warn)}: KubeJS 7 loads Java classes through a script context */
    public static dev.latvian.mods.rhino.NativeJavaClass loadJavaClass(Object manager, String name, boolean warn) {
        try {
            ClassLoader loader = manager.getClass().getClassLoader();
            Object factory = Class.forName("dev.latvian.mods.kubejs.script.ScriptManager", false, loader).getField("contextFactory").get(manager);
            Object cx = Class.forName("dev.latvian.mods.rhino.ContextFactory", false, factory.getClass().getClassLoader()).getMethod("enter").invoke(factory);
            return (dev.latvian.mods.rhino.NativeJavaClass) Class.forName("dev.latvian.mods.kubejs.script.KubeJSContext", false, loader)
                    .getMethod("loadJavaClass", String.class, boolean.class).invoke(cx, name, warn);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("KubeJS script manager cannot load Java classes", e);
        }
    }
}
