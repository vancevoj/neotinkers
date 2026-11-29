package neotinkers.legacy.mc.client;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/** Menu screens registered the 1.20.1 way. */
public final class LegacyScreens {
    private static Method register;

    private LegacyScreens() {
    }

    private static Map<?, ?> screens;

    /** MenuScreens' map of registered screens */
    private static Map<?, ?> screens() throws IllegalAccessException {
        if (screens == null) {
            for (Field f : MenuScreens.class.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) && Map.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    screens = (Map<?, ?>) f.get(null);
                    break;
                }
            }
        }
        return screens;
    }

    /**
     * {@code MenuScreens.register(type, constructor)}: Forge made it public, NeoForge 21.1 registers screens through
     * RegisterMenuScreensEvent and keeps the method private. Legacy addons call it from client setup, after that event.
     */
    public static <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void register(MenuType<? extends M> type,
                                                                                                 MenuScreens.ScreenConstructor<M, U> constructor) {
        try {
            if (register == null) {
                Method m = MenuScreens.class.getDeclaredMethod("register", MenuType.class, MenuScreens.ScreenConstructor.class);
                m.setAccessible(true);
                register = m;
            }
            // NeoForge registers native screens through RegisterMenuScreensEvent, which never calls MenuScreens.register:
            // addons that cancel a mod's registration with a mixin on it (Qikas TconLib replaces Tinkers' tool screen) see
            // nothing to cancel, so the addon's registration replaces the earlier one, as it does on Forge
            Map<?, ?> screens = screens();
            if (screens != null && screens.remove(type) != null) {
                org.slf4j.LoggerFactory.getLogger("NeoTinkersLegacy").info("Replaced the screen for {} with one a legacy addon registers",
                        net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(type));
            }
            register.invoke(null, type, constructor);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot register the screen for " + type, e);
        }
    }
}
