package slimeknights.tconstruct.plugin.emi;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.materials.definition.MaterialVariantId;
import slimeknights.tconstruct.library.modifiers.hook.build.CraftCountModifierHook;
import slimeknights.tconstruct.library.recipe.tinkerstation.building.ToolBuildingRecipe;
import slimeknights.tconstruct.library.tools.item.IModifiableDisplay;
import slimeknights.tconstruct.library.tools.layout.LayoutSlot;
import slimeknights.tconstruct.library.tools.nbt.MaterialIdNBT;
import slimeknights.tconstruct.library.tools.part.IToolPart;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static slimeknights.tconstruct.library.recipe.tinkerstation.building.ToolBuildingRecipe.X_OFFSET;
import static slimeknights.tconstruct.library.recipe.tinkerstation.building.ToolBuildingRecipe.Y_OFFSET;

/**
 * EMI display for tool building recipes, same as {@link slimeknights.tconstruct.plugin.jei.ToolBuildingCategory}:
 * the result follows the materials of the parts shown.
 */
public class ToolBuildingEmiRecipe extends BasicEmiRecipe implements TinkerStationRecipeHandler.Transferable {
  private static final ResourceLocation BACKGROUND_LOC = TConstruct.getResource("textures/gui/jei/tinker_station.png");
  private static final Component ANVIL = TConstruct.makeTranslation("jei", "tinkering.tool_building.anvil");
  private static final int WIDTH = 134;
  private static final int HEIGHT = 66;
  /** Largest number of material combinations precomputed for the result */
  private static final int MAX_STEPS = 512;

  private final ToolBuildingRecipe recipe;
  private final List<LayoutSlot> layoutSlots;
  /** Displayed stacks for each layout slot, part slots aligned with the result */
  private final List<List<ItemStack>> slotLists;
  private final List<ItemStack> resultList;
  private final ItemStack previewStack;

  public ToolBuildingEmiRecipe(ResourceLocation id, ToolBuildingRecipe recipe) {
    super(TConstructEmiCategories.TOOL_BUILDING, id, WIDTH, HEIGHT);
    this.recipe = recipe;
    this.layoutSlots = recipe.getLayoutSlots();

    List<List<ItemStack>> toolParts = recipe.getAllToolParts();
    List<List<ItemStack>> partsAndExtras = new ArrayList<>(toolParts);
    for (Ingredient ingredient : recipe.getExtraRequirements()) {
      partsAndExtras.add(Arrays.asList(ingredient.getItems()));
    }
    while (partsAndExtras.size() < layoutSlots.size()) {
      partsAndExtras.add(List.of());
    }

    int partCount = toolParts.size();
    List<ItemStack> displayOutput = recipe.getDisplayOutput();
    if (partCount > 0) {
      // the result is built from the materials of the parts shown, so precompute each step of the cycle
      int steps = 1;
      for (List<ItemStack> part : toolParts) {
        steps = Math.max(steps, part.size());
      }
      steps = Math.min(steps, MAX_STEPS);
      List<IToolPart> parts = recipe.getToolParts();
      List<List<ItemStack>> partSteps = new ArrayList<>(partCount);
      for (int i = 0; i < partCount; i++) {
        partSteps.add(new ArrayList<>(steps));
      }
      List<ItemStack> results = new ArrayList<>(steps);
      for (int step = 0; step < steps; step++) {
        List<MaterialVariantId> variants = new ArrayList<>(partCount + recipe.getExtraMaterials().size());
        for (int i = 0; i < partCount; i++) {
          ItemStack stack = TConstructEmiHelper.step(toolParts.get(i), step, ItemStack.EMPTY);
          partSteps.get(i).add(stack);
          variants.add(parts.get(i).getMaterial(stack));
        }
        variants.addAll(recipe.getExtraMaterials());
        results.add(CraftCountModifierHook.copyMaterials(new MaterialIdNBT(variants), recipe.getOutput(), recipe.getOutputCount()));
      }
      for (int i = 0; i < partCount; i++) {
        partsAndExtras.set(i, partSteps.get(i));
      }
      this.resultList = results;
    } else {
      this.resultList = displayOutput;
    }
    this.slotLists = partsAndExtras;

    // lookup lists use every variant
    for (List<ItemStack> part : toolParts) {
      this.inputs.add(TConstructEmiHelper.itemIngredient(part));
    }
    for (Ingredient ingredient : recipe.getExtraRequirements()) {
      if (!ingredient.isEmpty()) {
        this.inputs.add(EmiIngredient.of(ingredient));
      }
    }
    List<ItemStack> hidden = recipe.getHiddenInputs();
    if (!hidden.isEmpty()) {
      this.inputs.add(TConstructEmiHelper.itemIngredient(hidden));
    }
    for (ItemStack result : displayOutput) {
      if (!result.isEmpty()) {
        this.outputs.add(EmiStack.of(result));
      }
    }

    this.previewStack = recipe.getOutput() instanceof IModifiableDisplay modifiable ? modifiable.getRenderTool() : recipe.getOutput().asItem().getDefaultInstance();
  }

  @Override
  public List<EmiIngredient> getStationInputs() {
    // one input per layout slot, parts accept any material, as the JEI transfer fills them
    List<List<ItemStack>> toolParts = recipe.getAllToolParts();
    List<Ingredient> extras = recipe.getExtraRequirements();
    List<EmiIngredient> inputs = new ArrayList<>(layoutSlots.size());
    for (int i = 0; i < layoutSlots.size(); i++) {
      if (i < toolParts.size()) {
        inputs.add(toolParts.get(i).isEmpty() ? EmiStack.EMPTY : TConstructEmiHelper.itemIngredient(toolParts.get(i)));
      } else if (i - toolParts.size() < extras.size()) {
        inputs.add(EmiIngredient.of(extras.get(i - toolParts.size())));
      } else {
        inputs.add(EmiStack.EMPTY);
      }
    }
    return inputs;
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    // faded tool behind the slots, then faint slot backgrounds and opaque borders
    widgets.addDrawable(0, 0, WIDTH, HEIGHT, (graphics, mouseX, mouseY, delta) -> {
      PoseStack pose = graphics.pose();
      pose.pushPose();
      pose.translate(5, 6.5, 0);
      pose.scale(3.7f, 3.7f, 1.0f);
      graphics.renderItem(previewStack, 0, 0);
      pose.popPose();

      RenderSystem.enableBlend();
      RenderSystem.disableDepthTest();
      RenderSystem.setShaderColor(1, 1, 1, 0.82f);
      graphics.blit(BACKGROUND_LOC, 5, 6, 122, 77, 70, 60);
      RenderSystem.setShaderColor(1, 1, 1, 0.28f);
      for (LayoutSlot slot : layoutSlots) {
        graphics.blit(BACKGROUND_LOC, slot.getX() + X_OFFSET - 1, slot.getY() + Y_OFFSET - 1, 144, 59, 18, 18);
      }
      RenderSystem.setShaderColor(1, 1, 1, 1);
      for (LayoutSlot slot : layoutSlots) {
        graphics.blit(BACKGROUND_LOC, slot.getX() + X_OFFSET - 1, slot.getY() + Y_OFFSET - 1, 162, 59, 18, 18);
      }
      RenderSystem.disableBlend();
      RenderSystem.enableDepthTest();
    });

    // inputs by layout, parts cycle together with the result
    for (int i = 0; i < layoutSlots.size(); i++) {
      LayoutSlot slot = layoutSlots.get(i);
      widgets.add(TConstructEmiHelper.slot(slotLists.get(i), slot.getX() + X_OFFSET - 1, slot.getY() + Y_OFFSET - 1)).drawBack(false);
    }

    widgets.addTexture(EmiTexture.EMPTY_ARROW, 74, 22);
    widgets.add(TConstructEmiHelper.slot(resultList, WIDTH - 31, 18)).large(true).recipeContext(this);

    if (recipe.requiresAnvil()) {
      widgets.addTexture(BACKGROUND_LOC, 76, 44, 16, 16, 128, 61);
      widgets.addTooltipText(List.of(ANVIL), 76, 44, 16, 16);
    }
  }
}
