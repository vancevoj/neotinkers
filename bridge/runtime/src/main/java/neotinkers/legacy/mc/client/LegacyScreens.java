package neotinkers.legacy.mc.client;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

import java.lang.reflect.Method;

/** Menu screens registered the 1.20.1 way. */
public final class LegacyScreens {
    private static Method register;

    private LegacyScreens() {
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
            register.invoke(null, type, constructor);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot register the screen for " + type, e);
        }
    }
}
