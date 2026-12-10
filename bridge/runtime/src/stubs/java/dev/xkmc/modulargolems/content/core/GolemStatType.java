// Compile only stub of the Modular Golems 3 (1.21.1, xkmc, LGPL) golem stat type; never packaged.
package dev.xkmc.modulargolems.content.core;

public class GolemStatType {
    public GolemStatType(java.util.function.Supplier<net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute>> attribute, Kind kind, StatFilterType type) {
    }

    public GolemStatType(java.util.function.Supplier<net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute>> attribute, Kind kind, StatFilterType type, boolean noTooltip) {
    }

    public enum Kind {
        BASE, ADD, PERCENT
    }
}
