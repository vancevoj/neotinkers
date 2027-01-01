package slimeknights.tconstruct.library.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import slimeknights.tconstruct.TConstruct;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Render types used by Tinkers.
 * <p>
 * 26.3: render types can no longer be subclassed and blend, depth and cull state moved into render pipelines, so this is a plain holder.
 */
public final class TinkerRenderTypes {
  private TinkerRenderTypes() {}

  /** Translucent color, without improved transparency */
  private static final ColorTargetState TRANSLUCENT = new ColorTargetState(BlendFunction.TRANSLUCENT);
  /** No depth test and no depth write, so the lines are seen through everything */
  private static final DepthStencilState SEE_THROUGH = new DepthStencilState(CompareOp.ALWAYS_PASS, false);

  /**
   * Creates the lines pipeline seen through everything, matching the old error block state: translucent, no depth test and no depth write.
   * Since 26.4 a translucent render type needs a pipeline for each stage of improved transparency, drawing one without them crashes the game.
   * This does not use {@link RenderPipelines#lines}, as its pipelines always test the depth in those stages.
   * @param oitStage  Stage of improved transparency, or null when it is off
   */
  private static RenderPipeline seeThroughLines(@Nullable OitStage oitStage) {
    return RenderPipelines.dynamicPipeline(oitStage, TConstruct.getResource("see_through_lines"), stage -> {
      RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
        .withVertexShader("core/rendertype_lines")
        .withFragmentShader("core/rendertype_lines")
        .withCull(false)
        .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
        .withPrimitiveTopology(PrimitiveTopology.LINES);
      String name = "pipeline/see_through_lines";
      if (stage == null) {
        builder.withColorTargetState(TRANSLUCENT);
      } else {
        builder.withSnippet(switch (stage) {
          case DEPTH_BOUNDS -> RenderPipelines.OIT_DEPTH_BOUNDS_SNIPPET;
          case TRANSMITTANCE -> RenderPipelines.OIT_TRANSMITTANCE_SNIPPET;
          case ACCUMULATE -> RenderPipelines.OIT_ACCUMULATE_SNIPPET;
        });
        name += "_oit_" + stage.name().toLowerCase(Locale.ROOT);
      }
      // after the snippet, as that sets a depth test
      return builder.withDepthStencilState(SEE_THROUGH).withLocation(TConstruct.getResource(name)).build();
    });
  }

  /** Render type for the error block that is seen through everything, mostly based on {@link RenderTypes#LINES_TRANSLUCENT} */
  public static final RenderType ERROR_BLOCK = RenderType.create(
    TConstruct.resourceString("lines"),
    RenderSetup.builder(TinkerRenderTypes::seeThroughLines)
               .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup());

  /**
   * Render type for fluids, like {@link slimeknights.mantle.client.render.MantleRenderTypes#FLUID}, but disables cull so both sides show.
   * This is the vanilla entity translucent type, so it uses the {@code ENTITY} vertex format and stays compatible with shader packs.
   */
  public static final RenderType SMELTERY_FLUID = RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS);
}
