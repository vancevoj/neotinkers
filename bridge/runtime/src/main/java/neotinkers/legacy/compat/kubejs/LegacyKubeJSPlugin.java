package neotinkers.legacy.compat.kubejs;

import dev.latvian.mods.kubejs.event.EventGroupRegistry;
import dev.latvian.mods.kubejs.script.BindingRegistry;

/**
 * KubeJS 6's {@code KubeJSPlugin} class for 1.20.1 plugins, on KubeJS 7's plugin interface. {@code init},
 * {@code initStartup} and {@code afterInit} are the same methods on both; the others are called from their KubeJS 7
 * counterparts: {@code registerEvents()} from {@code registerEvents(EventGroupRegistry)} (event groups a plugin
 * registers the KubeJS 6 way are handed to KubeJS 7 there), {@code registerBindings(BindingsEvent)} from
 * {@code registerBindings(BindingRegistry)}, builder types added with KubeJS 6's RegistryInfo from
 * {@code registerBuilderTypes}, and {@code onServerReload()} once per server data load (world start and /reload), after
 * KubeJS reloaded the server scripts, as KubeJS 6 did (KubeJS 7 loads the server scripts twice on /reload, so its
 * after-scripts hook would run it twice).
 */
public class LegacyKubeJSPlugin implements dev.latvian.mods.kubejs.plugin.KubeJSPlugin {
    private static final java.util.List<LegacyKubeJSPlugin> PLUGINS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public LegacyKubeJSPlugin() {
        if (PLUGINS.isEmpty()) {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(LegacyKubeJSPlugin::serverDataLoading);
        }
        PLUGINS.add(this);
    }

    private static void serverDataLoading(net.neoforged.neoforge.event.AddReloadListenerEvent event) {
        for (LegacyKubeJSPlugin p : PLUGINS) {
            p.onServerReload();
        }
    }

    /* KubeJS 6 methods a plugin overrides */

    public void clientInit() {
    }

    public void onServerReload() {
    }

    public void registerEvents() {
    }

    public void registerBindings(LegacyBindingsEvent event) {
    }

    /* KubeJS 7 */

    @Override
    public void registerEvents(EventGroupRegistry registry) {
        registerEvents();
        LegacyKubeJS.registerPendingGroups(registry);
    }

    @Override
    public void registerBindings(BindingRegistry bindings) {
        registerBindings(new LegacyBindingsEvent(bindings));
    }

    @Override
    public void registerBuilderTypes(dev.latvian.mods.kubejs.registry.BuilderTypeRegistry registry) {
        LegacyRegistryInfo.registerPendingTypes(registry);
    }

    @Override
    public String toString() {
        return getClass().getName();
    }
}
