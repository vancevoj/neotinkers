package slimeknights.tconstruct.world.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.monster.slime.MagmaCubeModel;
import net.minecraft.client.renderer.entity.AbstractCubeMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.SlimeRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.monster.cubemob.Slime;
import slimeknights.tconstruct.TConstruct;

/** Renderer for the terracube, using the magma cube model. Size and squish scaling come from {@link AbstractCubeMobRenderer} */
public class TerracubeRenderer extends AbstractCubeMobRenderer<Slime,ArmoredSlimeRenderState,MagmaCubeModel> {
  private static final Identifier TEXTURE = TConstruct.getResource("textures/entity/terracube.png");
  /** Magma cube model with the texture layout from before 1.21.5, which the terracube texture uses */
  public static final ModelLayerLocation LAYER = new ModelLayerLocation(TConstruct.getResource("terracube"), "main");

  public TerracubeRenderer(EntityRendererProvider.Context context) {
    super(context, new MagmaCubeModel(context.bakeLayer(LAYER)));
    addLayer(new SlimeArmorLayer<>(this, context, true));
  }

  /**
   * Creates the terracube layer. Vanilla moved the magma cube to a 64x64 texture with a new layout, the terracube texture
   * keeps the old 64x32 layout, so this is the old magma cube layer: same segments, old texture offsets.
   */
  public static LayerDefinition createBodyLayer() {
    MeshDefinition mesh = new MeshDefinition();
    PartDefinition root = mesh.getRoot();
    for (int i = 0; i < 8; i++) {
      int u = 0;
      int v = i;
      if (i == 2) {
        u = 24;
        v = 10;
      } else if (i == 3) {
        u = 24;
        v = 19;
      }
      root.addOrReplaceChild("cube" + i, CubeListBuilder.create().texOffs(u, v).addBox(-4.0F, 16 + i, -4.0F, 8.0F, 1.0F, 8.0F), PartPose.ZERO);
    }
    root.addOrReplaceChild("inside_cube", CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 18.0F, -2.0F, 4.0F, 4.0F, 4.0F), PartPose.ZERO);
    return LayerDefinition.create(mesh, 64, 32);
  }

  @Override
  public ArmoredSlimeRenderState createRenderState() {
    return new ArmoredSlimeRenderState();
  }

  @Override
  public void extractRenderState(Slime entity, ArmoredSlimeRenderState state, float partialTicks) {
    super.extractRenderState(entity, state, partialTicks);
    SlimeArmorLayer.extractHelmet(entity, state);
  }

  @Override
  protected float getShadowRadius(SlimeRenderState state) {
    // the terracube always had a fixed shadow, unlike vanilla cube mobs
    return 0.25F;
  }

  @Override
  public Identifier getTextureLocation(ArmoredSlimeRenderState state) {
    return TEXTURE;
  }
}
