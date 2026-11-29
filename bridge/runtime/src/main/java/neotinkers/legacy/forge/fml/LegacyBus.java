package neotinkers.legacy.forge.fml;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;

import java.util.function.Supplier;

/** Forge's {@code Mod.EventBusSubscriber.Bus.bus()}: the game bus, or the mod bus of the mod being loaded. */
public final class LegacyBus {
    private LegacyBus() {
    }

    public static Supplier<IEventBus> bus(EventBusSubscriber.Bus bus) {
        if (bus == EventBusSubscriber.Bus.GAME) {
            return () -> NeoForge.EVENT_BUS;
        }
        return () -> FMLJavaModLoadingContext.get().getModEventBus();
    }
}
