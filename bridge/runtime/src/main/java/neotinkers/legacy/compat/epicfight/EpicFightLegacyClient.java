package neotinkers.legacy.compat.epicfight;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModLoader;
import net.neoforged.neoforge.common.NeoForge;
import yesman.epicfight.api.client.event.EpicFightClientEventHooks;
import yesman.epicfight.client.ClientEngine;
import yesman.epicfight.client.events.engine.ControlEngine;

/** Client side of {@link EpicFightLegacy}: item renderers, armor textures and the control engine. */
public final class EpicFightLegacyClient {
    private EpicFightLegacyClient() {
    }

    static void init(IEventBus modBus) {
        // patched item renderers: a mod bus event on 1.20.1, a registry hook on 21.17
        EpicFightClientEventHooks.Registry.PATCHED_ITEM.registerEvent(event ->
                ModLoader.postEvent(new PatchedRenderersEvent.RegisterItemRenderer(event)));
        // armor textures of animated armor: a game bus event on 1.20.1, a render hook on 21.17
        EpicFightClientEventHooks.Render.ANIMATED_ARMOR_TEXTURE.registerEvent(event ->
                NeoForge.EVENT_BUS.post(new AnimatedArmorTextureEvent(event)));
    }

    /** {@code ClientEngine.getInstance().controlEngine} */
    public static ControlEngine controlEngine(ClientEngine engine) {
        return ControlEngine.getInstance();
    }
}
