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

    /** Forge 1.20.1 {@code new SimpleBakedModel(..., renderTypes, renderTypesFast)}: NeoForge kept one group */
    public static net.minecraft.client.resources.model.SimpleBakedModel simpleBakedModel(java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> unculled,
            java.util.Map<net.minecraft.core.Direction, java.util.List<net.minecraft.client.renderer.block.model.BakedQuad>> culled, boolean ao, boolean blockLight,
            boolean gui3d, TextureAtlasSprite particle, net.minecraft.client.renderer.block.model.ItemTransforms transforms,
            net.minecraft.client.renderer.block.model.ItemOverrides overrides, net.neoforged.neoforge.client.RenderTypeGroup renderTypes,
            net.neoforged.neoforge.client.RenderTypeGroup renderTypesFast) {
        return new net.minecraft.client.resources.model.SimpleBakedModel(unculled, culled, ao, blockLight, gui3d, particle, transforms, overrides, renderTypes);
    }

    /** 1.20.1 {@code FaceBakery.bakeQuad(..., shade, modelLocation)}: 1.21.1 no longer takes the model location */
    public static net.minecraft.client.renderer.block.model.BakedQuad bakeQuad(net.minecraft.client.renderer.block.model.FaceBakery bakery, org.joml.Vector3f from,
            org.joml.Vector3f to, BlockElementFace face, TextureAtlasSprite sprite, net.minecraft.core.Direction facing,
            net.minecraft.client.resources.model.ModelState state, net.minecraft.client.renderer.block.model.BlockElementRotation rotation, boolean shade,
            net.minecraft.resources.ResourceLocation modelLocation) {
        return bakery.bakeQuad(from, to, face, sprite, facing, state, rotation, shade);
    }

    /** a call to 1.20.1 {@code IUnbakedGeometry.bake(..., modelLocation)}: 1.21.1 bakes without the model location */
    public static BakedModel bakeGeometry(net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry<?> geometry, IGeometryBakingContext context,
            ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, net.minecraft.client.resources.model.ModelState state,
            net.minecraft.client.renderer.block.model.ItemOverrides overrides, net.minecraft.resources.ResourceLocation modelLocation) {
        return geometry.bake(context, baker, sprites, state, overrides);
    }

    /** 1.20.1 {@code ModelManager.getModel(location)} of an additional model: registered as a standalone model in 1.21.1 */
    public static BakedModel getModel(net.minecraft.client.resources.model.ModelManager manager, net.minecraft.resources.ResourceLocation location) {
        return manager.getModel(net.minecraft.client.resources.model.ModelResourceLocation.standalone(location));
    }

    /**
     * Tinkers 1.20.1 {@code FancyItemFrameRenderer.LOCATIONS_MODEL}: plain model locations then, standalone model
     * locations in Neo Tinkers' 1.21.1. Legacy code reads them as plain locations (to register them as additional
     * models, which makes the same standalone models).
     */
    public static java.util.Map<?, ResourceLocation> frameModels() {
        return idsOf(slimeknights.tconstruct.gadgets.client.FancyItemFrameRenderer.LOCATIONS_MODEL);
    }

    /** Tinkers 1.20.1 {@code FancyItemFrameRenderer.LOCATIONS_MODEL_MAP} */
    public static java.util.Map<?, ResourceLocation> frameMapModels() {
        return idsOf(slimeknights.tconstruct.gadgets.client.FancyItemFrameRenderer.LOCATIONS_MODEL_MAP);
    }

    private static <K> java.util.Map<K, ResourceLocation> idsOf(java.util.Map<K, net.minecraft.client.resources.model.ModelResourceLocation> models) {
        java.util.Map<K, ResourceLocation> out = new java.util.LinkedHashMap<>();
        models.forEach((k, v) -> out.put(k, v.id()));
        return java.util.Collections.unmodifiableMap(out);
    }
}
