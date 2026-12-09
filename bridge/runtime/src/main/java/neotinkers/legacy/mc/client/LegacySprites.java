package neotinkers.legacy.mc.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;

/** Sprite calls that changed in 1.21.1. */
public final class LegacySprites {
    private LegacySprites() {
    }

    /** {@code new SpriteContents(id, size, image, animation)}: 1.21.1 takes all the metadata of the texture, the animation is one section of it. */
    public static SpriteContents contents(ResourceLocation id, FrameSize size, NativeImage image, AnimationMetadataSection animation) {
        ResourceMetadata metadata = animation == null || animation == AnimationMetadataSection.EMPTY
            ? ResourceMetadata.EMPTY
            : new ResourceMetadata.Builder().put(AnimationMetadataSection.SERIALIZER, animation).build();
        return new SpriteContents(id, size, image, metadata);
    }
}
