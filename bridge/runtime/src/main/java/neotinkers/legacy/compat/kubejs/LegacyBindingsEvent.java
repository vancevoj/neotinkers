package neotinkers.legacy.compat.kubejs;

import dev.latvian.mods.kubejs.script.BindingRegistry;

/** KubeJS 6's {@code BindingsEvent} on KubeJS 7's binding registry. */
public class LegacyBindingsEvent {
    private final BindingRegistry bindings;

    public LegacyBindingsEvent(BindingRegistry bindings) {
        this.bindings = bindings;
    }

    public void add(String name, Object value) {
        bindings.add(name, value);
    }
}
