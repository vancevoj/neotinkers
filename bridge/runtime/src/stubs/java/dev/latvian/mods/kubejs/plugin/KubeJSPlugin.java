package dev.latvian.mods.kubejs.plugin;

/** Compile only stub of KubeJS 7's plugin interface: the methods the bridge's KubeJS 6 plugin adapter implements. */
public interface KubeJSPlugin {
    default void init() {
    }

    default void initStartup() {
    }

    default void afterInit() {
    }

    default void registerBuilderTypes(dev.latvian.mods.kubejs.registry.BuilderTypeRegistry registry) {
    }

    default void registerEvents(dev.latvian.mods.kubejs.event.EventGroupRegistry registry) {
    }

    default void registerBindings(dev.latvian.mods.kubejs.script.BindingRegistry bindings) {
    }
}
