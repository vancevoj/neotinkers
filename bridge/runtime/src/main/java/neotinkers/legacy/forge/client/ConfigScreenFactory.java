package neotinkers.legacy.forge.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.function.BiFunction;

/**
 * Forge's {@code ConfigScreenHandler.ConfigScreenFactory}: the config screen of a mod, built from the game and the
 * parent screen. Registering it as an extension point registers a NeoForge {@code IConfigScreenFactory} instead (see
 * {@link LegacyConfigScreens}). Safe to load on a dedicated server: the client types only appear in generics.
 */
public record ConfigScreenFactory(BiFunction<Minecraft, Screen, Screen> screenFunction) {
}
