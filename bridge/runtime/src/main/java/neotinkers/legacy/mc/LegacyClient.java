package neotinkers.legacy.mc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.util.FastColor;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** Client rendering and timing calls that changed in 1.21.1. Client only. */
public final class LegacyClient {
    private LegacyClient() {
    }

    public static float deltaFrameTime(Minecraft mc) {
        return mc.getTimer().getGameTimeDeltaTicks();
    }

    public static float partialTick(Minecraft mc) {
        return mc.getTimer().getGameTimeDeltaPartialTick(true);
    }

    public static RenderType armorTrimsSheet() {
        return Sheets.armorTrimsSheet(false);
    }

    /** 1.21.1 vertices are built with float setters and end implicitly. */
    public static VertexConsumer vertex(VertexConsumer consumer, double x, double y, double z) {
        return consumer.addVertex((float) x, (float) y, (float) z);
    }

    public static VertexConsumer normal(VertexConsumer consumer, Matrix3f matrix, float x, float y, float z) {
        Vector3f n = matrix.transform(new Vector3f(x, y, z)).normalize();
        return consumer.setNormal(n.x(), n.y(), n.z());
    }

    public static void endVertex(VertexConsumer consumer) {
    }

    /** 1.20.1 fixed vertex colors: 1.21.1 consumers have none (only buffer builders used them) */
    public static void defaultColor(VertexConsumer consumer, int r, int g, int b, int a) {
    }

    public static void unsetDefaultColor(VertexConsumer consumer) {
    }

    /** 1.21.1 hands vertex positions as floats to a consumer whose 1.20.1 method took doubles */
    public static double toDouble(float value) {
        return value;
    }

    /** Model colors are one packed ARGB int in 1.21.1. */
    public static float red(int argb) {
        return FastColor.ARGB32.red(argb) / 255F;
    }

    public static float green(int argb) {
        return FastColor.ARGB32.green(argb) / 255F;
    }

    public static float blue(int argb) {
        return FastColor.ARGB32.blue(argb) / 255F;
    }

    public static float alpha(int argb) {
        return FastColor.ARGB32.alpha(argb) / 255F;
    }

    public static void renderToBuffer(Model model, PoseStack pose, VertexConsumer consumer, int light, int overlay,
                                      float r, float g, float b, float a) {
        model.renderToBuffer(pose, consumer, light, overlay, FastColor.ARGB32.colorFromFloat(a, r, g, b));
    }

    /** Collector for {@code initializeClient} style hooks: keeps the last accepted value, like Forge did. */
    public static java.util.function.Consumer<?> collector() {
        return new LastWins();
    }

    /** Hands the collected value (if any) to the real consumer, once. */
    @SuppressWarnings("unchecked")
    public static void flush(java.util.function.Consumer<?> collector, java.util.function.Consumer<?> target) {
        Object v = ((LastWins) collector).value;
        if (v != null) {
            ((java.util.function.Consumer<Object>) target).accept(v);
        }
    }

    private static final class LastWins implements java.util.function.Consumer<Object> {
        private Object value;

        @Override
        public void accept(Object o) {
            value = o;
        }
    }

    /** {@code RenderLevelStageEvent.getPartialTick()} returned the frame's partial tick. */
    public static float renderStagePartialTick(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        return event.getPartialTick().getGameTimeDeltaPartialTick(false);
    }

    /** {@code new PostChain(textures, resources, target, id)}: the resources argument is a ResourceProvider now. */
    public static net.minecraft.client.renderer.PostChain postChain(net.minecraft.client.renderer.texture.TextureManager textures,
            net.minecraft.server.packs.resources.ResourceManager resources, com.mojang.blaze3d.pipeline.RenderTarget target,
            net.minecraft.resources.ResourceLocation id) throws java.io.IOException {
        return new net.minecraft.client.renderer.PostChain(textures, resources, target, id);
    }

    /** {@code MobEffectTextureManager.get(effect)}: takes the holder now. */
    public static net.minecraft.client.renderer.texture.TextureAtlasSprite effectSprite(net.minecraft.client.resources.MobEffectTextureManager textures,
            net.minecraft.world.effect.MobEffect effect) {
        return textures.get(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect));
    }
}
