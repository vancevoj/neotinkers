package neotinkers.legacy.mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterNamedRenderTypesEvent;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.mantle.client.model.util.SimpleBlockModel;
import slimeknights.tconstruct.library.client.GuiUtil;

import java.util.function.Function;

/** 1.20.1 model and client registration calls that changed shape in 1.21.1. */
public final class LegacyModels {
    private LegacyModels() {
    }

    /** Forge 1.20.1 named loaders by path in the registering mod's namespace. */
    public static void registerGeometryLoader(ModelEvent.RegisterGeometryLoaders event, String name, IGeometryLoader<?> loader) {
        event.register(ResourceLocation.fromNamespaceAndPath(ModLoadingContext.get().getActiveNamespace(), name), loader);
    }

    /** Forge 1.20.1 named render types by path in the registering mod's namespace. */
    public static void registerNamedRenderType(RegisterNamedRenderTypesEvent event, String name, RenderType blockRenderType, RenderType entityRenderType) {
        event.register(ResourceLocation.fromNamespaceAndPath(ModLoadingContext.get().getActiveNamespace(), name), blockRenderType, entityRenderType);
    }

    /** {@code BlockElementFace.texture} was a public field, it is a record component now. */
    public static String faceTexture(BlockElementFace face) {
        return face.texture();
    }

    /** Baking no longer takes the model location. */
    public static BakedModel bakeBlockModel(BlockModel model, ModelBaker baker, BlockModel owner, Function<Material, TextureAtlasSprite> sprites,
                                            ModelState state, ResourceLocation location, boolean guiLight3d) {
        return model.bake(baker, owner, sprites, state, guiLight3d);
    }

    /** Mantle's simple model baking no longer takes the model location. */
    public static BakedModel bakeSimpleModel(SimpleBlockModel model, IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites,
                                             ModelState state, ItemOverrides overrides, ResourceLocation location) {
        return model.bake(context, baker, sprites, state, overrides);
    }

    /**
     * Tinkers' tiled fluid drawing took a pose stack in 1.20.1 and takes GuiGraphics now: draws through GuiGraphics
     * sharing the game's buffers, at the pose the caller had.
     */
    public static void renderTiledFluid(PoseStack matrices, AbstractContainerScreen<?> screen, FluidStack stack, int x, int y, int width, int height, int depth) {
        GuiGraphics same = neotinkers.legacy.mc.LegacyGui.graphicsOf(matrices);
        if (same != null) {
            // the pose stack of the graphics Neo Tinkers' drew with: draw with that graphics, as Forge did
            GuiUtil.renderTiledFluid(same, screen, stack, x, y, width, height, depth);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics graphics = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        graphics.pose().last().pose().set(matrices.last().pose());
        graphics.pose().last().normal().set(matrices.last().normal());
        GuiUtil.renderTiledFluid(graphics, screen, stack, x, y, width, height, depth);
        graphics.flush();
    }
}
