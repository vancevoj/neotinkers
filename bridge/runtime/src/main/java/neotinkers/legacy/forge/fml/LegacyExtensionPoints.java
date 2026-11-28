package neotinkers.legacy.forge.fml;

import neotinkers.legacy.LegacyRuntime;
import neotinkers.legacy.forge.client.ConfigScreenFactory;
import neotinkers.legacy.forge.client.LegacyConfigScreens;
import net.neoforged.fml.IExtensionPoint;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.function.Supplier;

/**
 * Forge's {@code ModLoadingContext.registerExtensionPoint(Class, Supplier)}. The two extension points addons register
 * changed in NeoForge 21: the display test moved to {@code neoforge.mods.toml} (ignored here) and the config screen
 * factory became {@code IConfigScreenFactory} (registered for the addon on the client). Anything else that is a real
 * NeoForge extension point is passed through to the mod container.
 */
public final class LegacyExtensionPoints {
    private LegacyExtensionPoints() {
    }

    /** Target of the rewritten {@code ModLoadingContext.registerExtensionPoint} call. */
    public static void register(ModLoadingContext context, Class<?> point, Supplier<?> extension) {
        ModContainer active = context.getActiveContainer();
        if (active == null) {
            throw new IllegalStateException("extension point " + point.getName() + " registered while no mod is being loaded");
        }
        register(active, point, extension);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void register(ModContainer container, Class<?> point, Supplier<?> extension) {
        if (point == DisplayTest.class) {
            return;
        }
        if (point == ConfigScreenFactory.class) {
            if (FMLEnvironment.dist.isClient()) {
                LegacyConfigScreens.register(container, (ConfigScreenFactory) extension.get());
            }
            return;
        }
        if (IExtensionPoint.class.isAssignableFrom(point)) {
            container.registerExtensionPoint((Class) point, (Supplier) extension);
            return;
        }
        LegacyRuntime.LOG.warn("Ignoring Forge extension point {} of mod {}: it has no NeoForge equivalent", point.getName(),
                container.getModId());
    }
}
