package neotinkers.legacy.mc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.FastColor;

/** Client model calls whose color arguments became one packed ARGB int in 1.21.1. */
public final class LegacyClientModels {
    private LegacyClientModels() {
    }

    public static void render(ModelPart part, PoseStack pose, VertexConsumer consumer, int light, int overlay, float r, float g, float b, float a) {
        part.render(pose, consumer, light, overlay, FastColor.ARGB32.colorFromFloat(a, r, g, b));
    }
}
