package neotinkers.legacy.forge.fml;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;

/**
 * Forge's {@code ModLoadingContext.registerConfig(...)}: NeoForge moved config registration to the mod container, so
 * the rewritten call registers the spec on the container FML has active (the addon itself while it loads).
 */
public final class LegacyConfig {
    private LegacyConfig() {
    }

    public static void register(ModLoadingContext context, ModConfig.Type type, IConfigSpec spec) {
        container(context).registerConfig(type, spec);
    }

    public static void register(ModLoadingContext context, ModConfig.Type type, IConfigSpec spec, String fileName) {
        container(context).registerConfig(type, spec, fileName);
    }

    private static ModContainer container(ModLoadingContext context) {
        ModContainer active = context.getActiveContainer();
        if (active == null) {
            throw new IllegalStateException("config registered while no mod is being loaded");
        }
        return active;
    }

    /**
     * Forge 47's {@code ConfigValue.get()}: before the config is loaded (a server config read while the first datapacks
     * load, by a recipe condition) it returned the default value in production; NeoForge throws.
     */
    public static Object value(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<?> value) {
        try {
            return value.get();
        } catch (IllegalStateException notLoaded) {
            return value.getDefault();
        }
    }
}
