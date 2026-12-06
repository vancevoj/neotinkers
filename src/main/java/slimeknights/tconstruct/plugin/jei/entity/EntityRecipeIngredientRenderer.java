package slimeknights.tconstruct.plugin.jei.entity;

import net.minecraft.client.gui.GuiGraphics;
import slimeknights.mantle.plugin.jei.entity.EntityIngredientRenderer;
import slimeknights.mantle.recipe.ingredient.EntityIngredient.EntityInput;
import slimeknights.tconstruct.plugin.EntityRecipeRenderer;

import javax.annotation.Nullable;

/**
 * Mantle's JEI entity renderer with the drawing replaced by {@link EntityRecipeRenderer}, as Mantle's version draws at
 * 0,0 and the entity is clipped away, so entity melting and severing showed no entity. Tooltips stay Mantle's.
 */
public class EntityRecipeIngredientRenderer extends EntityIngredientRenderer {
  private final int size;

  public EntityRecipeIngredientRenderer(int size) {
    super(size);
    this.size = size;
  }

  @Override
  public void render(GuiGraphics graphics, @Nullable EntityInput input) {
    if (input != null) {
      EntityRecipeRenderer.render(graphics, input.type(), size);
    }
  }
}
