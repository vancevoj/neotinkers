package slimeknights.tconstruct.plugin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import slimeknights.mantle.Mantle;
import slimeknights.tconstruct.TConstruct;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Draws entities in JEI and EMI recipes (entity melting and severing). Same as Mantle's JEI entity renderer, except it
 * draws at the absolute screen position: the 1.21 entity renderer clips to a screen rectangle, which ignores the
 * translation recipe viewers apply, so drawing at 0,0 clipped the entity away and showed nothing.
 */
public final class EntityRecipeRenderer {
  private EntityRecipeRenderer() {}

  private static final ResourceLocation MISSING = Mantle.getResource("textures/item/missingno.png");
  /** Entity types that will not render, as they either errored or are not living */
  private static final Set<EntityType<?>> IGNORED_ENTITIES = new HashSet<>();
  /** Cache of entities for each entity type, cleared on reload */
  private static final Map<EntityType<?>,Entity> ENTITY_MAP = new HashMap<>();

  public static void clearCache() {
    ENTITY_MAP.clear();
  }

  /** Draws the entity in a square of the given size */
  public static void render(GuiGraphics graphics, EntityType<?> type, int size) {
    Level world = Minecraft.getInstance().level;
    if (world != null && !IGNORED_ENTITIES.contains(type)) {
      // players cannot be created from the type, use the client player instead
      Entity entity = type == EntityType.PLAYER ? Minecraft.getInstance().player : ENTITY_MAP.computeIfAbsent(type, t -> t.create(world));
      if (entity instanceof LivingEntity living) {
        // scale down large mobs, but don't scale up small ones
        int scale = size / 2;
        float height = entity.getBbHeight();
        float width = entity.getBbWidth();
        if (height > 2 || width > 2) {
          scale = (int)(size / Math.max(height, width));
        }
        try {
          // the entity renderer clips to a screen rectangle, which ignores the translation EMI applies to widgets,
          // so draw at the absolute position with the translation removed
          PoseStack pose = graphics.pose();
          Matrix4f matrix = pose.last().pose();
          int x = Math.round(matrix.m30());
          int y = Math.round(matrix.m31());
          pose.pushPose();
          pose.translate(-x, -y, 0);
          try {
            InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x, y, x + size, y + size, scale, 0.0F, x + size / 2f, y + size, living);
          } finally {
            pose.popPose();
          }
          return;
        } catch (Exception e) {
          TConstruct.LOG.error("Error drawing entity {}", BuiltInRegistries.ENTITY_TYPE.getKey(type), e);
          IGNORED_ENTITIES.add(type);
          ENTITY_MAP.remove(type);
        }
      } else {
        IGNORED_ENTITIES.add(type);
        ENTITY_MAP.remove(type);
      }
    }
    // fallback, draw a pink and black spawn egg
    RenderSystem.setShader(GameRenderer::getPositionTexShader);
    RenderSystem.setShaderColor(1, 1, 1, 1);
    int offset = (size - 16) / 2;
    graphics.blit(MISSING, offset, offset, 0, 0, 16, 16, 16, 16);
  }

}
