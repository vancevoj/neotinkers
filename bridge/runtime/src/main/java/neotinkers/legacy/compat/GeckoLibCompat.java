package neotinkers.legacy.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;

/** GeckoLib 4 (1.20.1) calls whose shape changed in GeckoLib 4.9 (1.21.1). Only loaded by addons that need GeckoLib. */
public final class GeckoLibCompat {
    private GeckoLibCompat() {
    }

    /** 1.20.1 took red, green, blue and alpha floats; 4.9 takes a packed ARGB colour */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void reRender(GeoRenderer renderer, BakedGeoModel model, PoseStack pose, MultiBufferSource buffers, GeoAnimatable animatable,
                                RenderType renderType, VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay,
                                float red, float green, float blue, float alpha) {
        renderer.reRender(model, pose, buffers, animatable, renderType, buffer, partialTick, packedLight, packedOverlay,
                FastColor.ARGB32.colorFromFloat(alpha, red, green, blue));
    }
}
