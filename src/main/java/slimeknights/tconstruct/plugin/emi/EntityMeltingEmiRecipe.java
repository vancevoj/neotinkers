package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.widget.TextWidget.Alignment;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.mantle.fluid.tooltip.FluidTooltipHandler;
import slimeknights.mantle.recipe.ingredient.EntityIngredient;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.recipe.FluidValues;
import slimeknights.tconstruct.library.recipe.entitymelting.EntityMeltingRecipe;

import java.awt.Color;
import java.util.List;

/**
 * EMI recipe for melting entities in the smeltery or melter, same as {@link slimeknights.tconstruct.plugin.jei.entity.EntityMeltingRecipeCategory}.
 */
public class EntityMeltingEmiRecipe extends BasicEmiRecipe {
  private static final ResourceLocation BACKGROUND_LOC = AbstractMeltingEmiRecipe.BACKGROUND_LOC;
  private static final String KEY_PER_HEARTS = TConstruct.makeTranslationKey("jei", "entity_melting.per_hearts");
  private static final Component TOOLTIP_PER_HEART = Component.translatable(TConstruct.makeTranslationKey("jei", "entity_melting.per_heart")).withStyle(ChatFormatting.GRAY);

  private final EntityMeltingRecipe recipe;
  private final List<FluidStack> fuels;

  public EntityMeltingEmiRecipe(ResourceLocation id, EntityMeltingRecipe recipe) {
    super(TConstructEmiCategories.ENTITY_MELTING, id, 150, 62);
    this.recipe = recipe;
    // spawn eggs stand in for the entities for lookup
    List<ItemStack> eggs = recipe.getIngredient().getEggs();
    if (eggs.stream().anyMatch(stack -> !stack.isEmpty())) {
      this.inputs.add(TConstructEmiHelper.itemIngredient(eggs));
    }
    FluidStack output = recipe.getOutput();
    if (!output.isEmpty()) {
      this.outputs.add(TConstructEmiHelper.fluid(output));
    }
    this.fuels = EmiFuels.getUsableFuels(1);
    if (!fuels.isEmpty()) {
      this.catalysts.add(TConstructEmiHelper.fluidIngredient(fuels));
    }
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    widgets.addTexture(BACKGROUND_LOC, 0, 0, 150, 62, 0, 41);

    // entities
    EntityIngredient ingredient = recipe.getIngredient();
    EmiEntityRenderer.add(widgets, ingredient.getDisplay(), 19, 11, 32);

    widgets.addAnimatedTexture(BACKGROUND_LOC, 71, 21, 24, 17, 150, 41, 200 * 50, true, false, false);
    int damage = recipe.getDamage();
    widgets.addText(Component.literal(Float.toString(damage / 2f)), 84, 8, Color.RED.getRGB(), false).horizontalAlign(Alignment.END);

    // output, with the rate per heart
    FluidStack output = recipe.getOutput();
    widgets.add(TConstructEmiHelper.tank(List.of(output), 115, 11, 16, 32, FluidValues.INGOT * 2, (fluid, list) -> {
      FluidTooltipHandler.appendMaterial(fluid, list);
      if (damage == 2) {
        list.add(TOOLTIP_PER_HEART);
      } else {
        list.add(Component.translatable(KEY_PER_HEARTS, damage / 2f).withStyle(ChatFormatting.GRAY));
      }
    })).drawBack(false).recipeContext(this);

    // any fuel works
    if (!fuels.isEmpty()) {
      widgets.add(TConstructEmiHelper.tank(fuels, 75, 43, 16, 16, 1, null)).drawBack(false).catalyst(true);
      widgets.addTexture(BACKGROUND_LOC, 75, 43, 16, 16, 150, 74);
    }
  }
}
