package neotinkers.legacy.compat.epicfight;

import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import yesman.epicfight.api.client.event.types.registry.RegisterPatchedRenderersEvent;
import yesman.epicfight.client.renderer.patched.item.RenderItemBase;

import java.util.function.Function;

/** Epic Fight 20.x's {@code PatchedRenderersEvent} (mod bus, client), posted from 21.17's renderer registry hooks. */
public abstract class PatchedRenderersEvent extends Event implements IModBusEvent {
    public static class RegisterItemRenderer extends PatchedRenderersEvent {
        private final RegisterPatchedRenderersEvent.Item event;

        public RegisterItemRenderer(RegisterPatchedRenderersEvent.Item event) {
            this.event = event;
        }

        public void addItemRenderer(ResourceLocation id, Function<JsonElement, RenderItemBase> factory) {
            event.addItemRenderer(id, factory);
        }
    }
}
