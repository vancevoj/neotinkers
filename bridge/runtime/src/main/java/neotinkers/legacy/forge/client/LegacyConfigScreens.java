package neotinkers.legacy.forge.client;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Client only: turns a Forge {@link ConfigScreenFactory} into the NeoForge {@link IConfigScreenFactory} extension
 * point of the addon, so the mod list shows its config button. Only called when running on the client.
 */
public final class LegacyConfigScreens {
    private LegacyConfigScreens() {
    }

    public static void register(ModContainer container, ConfigScreenFactory factory) {
        IConfigScreenFactory screens = (mod, parent) -> factory.screenFunction().apply(Minecraft.getInstance(), parent);
        container.registerExtensionPoint(IConfigScreenFactory.class, screens);
    }
}
