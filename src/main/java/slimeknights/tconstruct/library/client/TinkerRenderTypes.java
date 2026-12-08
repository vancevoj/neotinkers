package slimeknights.tconstruct.library.client;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.LineRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import slimeknights.tconstruct.TConstruct;

/**
 * Render types used by Tinkers.
 * <p>
 * 26.3: render types can no longer be subclassed and blend, depth and cull state moved into render pipelines, so this is a plain holder.
 */
public final class TinkerRenderTypes {
  private TinkerRenderTypes() {}

  /**
   * Line variant seen through everything, matching the old error block state: translucent, no depth test and no depth write.
   * Since 26.4 line pipelines are created from a variant, like the vanilla {@link LineRenderPipelineVariant#TRANSLUCENT}.
   */
  private static final LineRenderPipelineVariant SEE_THROUGH_LINES = new LineRenderPipelineVariant(
    "tconstruct_see_through", new ColorTargetState(BlendFunction.TRANSLUCENT), new DepthStencilState(CompareOp.ALWAYS_PASS, false), false);

  /** Render type for the error block that is seen through everything, mostly based on {@link RenderTypes#LINES_TRANSLUCENT} */
  public static final RenderType ERROR_BLOCK = RenderType.create(
    TConstruct.resourceString("lines"),
    RenderSetup.nonOitBuilder(RenderPipelines.lines(new RenderPipelines.LinesParameters(SEE_THROUGH_LINES, null)))
               .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup());

  /**
   * Render type for fluids, like {@link slimeknights.mantle.client.render.MantleRenderTypes#FLUID}, but disables cull so both sides show.
   * This is the vanilla entity translucent type, so it uses the {@code ENTITY} vertex format and stays compatible with shader packs.
   */
  public static final RenderType SMELTERY_FLUID = RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS);
}
