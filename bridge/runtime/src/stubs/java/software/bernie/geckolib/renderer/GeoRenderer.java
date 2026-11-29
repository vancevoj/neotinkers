// Compile only stub of the GeckoLib 4.9 (1.21.1) API the bridge calls; never packaged, the real library is installed with the addons that need it.
package software.bernie.geckolib.renderer;

public interface GeoRenderer<T extends software.bernie.geckolib.animatable.GeoAnimatable> {
    default void reRender(software.bernie.geckolib.cache.object.BakedGeoModel model, com.mojang.blaze3d.vertex.PoseStack poseStack,
                          net.minecraft.client.renderer.MultiBufferSource bufferSource, T animatable, net.minecraft.client.renderer.RenderType renderType,
                          com.mojang.blaze3d.vertex.VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay, int colour) {
        throw new AssertionError();
    }
}
