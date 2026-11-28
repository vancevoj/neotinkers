package neotinkers.legacy.forge.fml;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.IExtensionPoint;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;

import java.util.function.Supplier;

/**
 * Stands in for Forge's {@code net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext}. NeoForge hands the mod
 * event bus to the mod constructor instead; this class reaches the same bus through the mod container FML has active
 * while the addon runs ({@link ModLoadingContext#getActiveContainer()}), which is the addon itself during its
 * constructor and its mod bus events.
 */
public final class FMLJavaModLoadingContext {
    private final ModContainer container;

    private FMLJavaModLoadingContext(ModContainer container) {
        this.container = container;
    }

    /** The context of the mod FML is currently loading. */
    public static FMLJavaModLoadingContext get() {
        ModContainer active = ModLoadingContext.get().getActiveContainer();
        if (active == null) {
            throw new IllegalStateException("FMLJavaModLoadingContext.get() called while no mod is being loaded");
        }
        return new FMLJavaModLoadingContext(active);
    }

    /** The mod event bus of this mod. */
    public IEventBus getModEventBus() {
        IEventBus bus = container.getEventBus();
        if (bus == null) {
            throw new IllegalStateException("mod " + container.getModId() + " has no event bus");
        }
        return bus;
    }

    public ModContainer getContainer() {
        return container;
    }

    public void registerConfig(ModConfig.Type type, IConfigSpec spec) {
        container.registerConfig(type, spec);
    }

    public void registerConfig(ModConfig.Type type, IConfigSpec spec, String fileName) {
        container.registerConfig(type, spec, fileName);
    }

    public <T extends IExtensionPoint> void registerExtensionPoint(Class<T> point, Supplier<T> extension) {
        LegacyExtensionPoints.register(container, point, extension);
    }
}
