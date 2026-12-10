package yesman.epicfight.api.client.event.types.registry;
/** Compile stub of Epic Fight 21.17 (never packaged) */
public abstract class RegisterPatchedRenderersEvent extends yesman.epicfight.api.event.Event {
    public static class Item extends RegisterPatchedRenderersEvent {
        public void addItemRenderer(net.minecraft.resources.ResourceLocation id, java.util.function.Function<com.google.gson.JsonElement, yesman.epicfight.client.renderer.patched.item.RenderItemBase> factory) {}
    }
}
