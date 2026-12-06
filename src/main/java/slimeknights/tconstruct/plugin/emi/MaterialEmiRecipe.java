package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.mantle.util.RegistryHelper;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.common.TinkerTags;
import slimeknights.tconstruct.library.client.materials.MaterialTooltipCache;
import slimeknights.tconstruct.library.materials.definition.MaterialVariant;
import slimeknights.tconstruct.library.materials.definition.MaterialVariantId;
import slimeknights.tconstruct.library.recipe.material.IDisplayMaterialRecipe;
import slimeknights.tconstruct.library.tools.helper.ToolBuildHandler;
import slimeknights.tconstruct.library.tools.item.IModifiable;
import slimeknights.tconstruct.library.tools.part.IMaterialItem;
import slimeknights.tconstruct.tools.TinkerToolParts;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * EMI recipe for the materials category, same as {@link slimeknights.tconstruct.plugin.jei.material.MaterialCategory}:
 * how to get a material (items, fluid, or composite from another material) with its parts and tools.
 */
public class MaterialEmiRecipe extends BasicEmiRecipe {
  private static final Component CRAFTABLE = TConstruct.makeTranslation("jei", "materials.craftable");
  private static final Component UNCRAFTABLE = TConstruct.makeTranslation("jei", "materials.uncraftable");
  private static final Component LEFTOVER = TConstruct.makeTranslation("jei", "materials.leftover").withStyle(ChatFormatting.GRAY);
  private static final Component COMPOSITE = TConstruct.makeTranslation("jei", "materials.composite").withStyle(ChatFormatting.GRAY);
  private static final String KEY_VALUE = TConstruct.makeTranslationKey("jei", "materials.value");
  private static final Component VALUE_TOOLTIP = TConstruct.makeTranslation("jei", "materials.value.tooltip");
  private static final String KEY_AMOUNT = TConstruct.makeTranslationKey("jei", "materials.amount");
  private static final Component AMOUNT_TOOLTIP = TConstruct.makeTranslation("jei", "materials.amount.tooltip");
  private static final String KEY_MATERIAL = "jei.tconstruct.material_ingredient";

  /** Display tools and parts for each material, cleared on reload */
  private static final Map<MaterialVariant,List<ItemStack>> TOOLS = new ConcurrentHashMap<>();
  private static final Map<MaterialVariantId,List<ItemStack>> PARTS = new ConcurrentHashMap<>();

  private final IDisplayMaterialRecipe recipe;
  private final List<ItemStack> items;
  private final List<FluidStack> fluids;

  public MaterialEmiRecipe(ResourceLocation id, IDisplayMaterialRecipe recipe) {
    super(TConstructEmiCategories.MATERIALS, id, 132, 36);
    this.recipe = recipe;
    this.items = recipe.getDisplayItems();
    this.fluids = recipe.getFluids();
    if (!items.isEmpty()) {
      this.inputs.add(TConstructEmiHelper.itemIngredient(items));
      ItemStack leftover = recipe.getLeftover();
      if (!leftover.isEmpty()) {
        this.outputs.add(EmiStack.of(leftover));
      }
    }
    if (!fluids.isEmpty()) {
      this.inputs.add(TConstructEmiHelper.fluidIngredient(fluids));
    }
    MaterialVariant input = recipe.getInput();
    if (input != null) {
      this.inputs.add(EmiStack.of(materialIcon(input.getVariant())));
    }
    // the material itself, shown as a repair kit like the JEI material ingredient
    this.outputs.add(EmiStack.of(materialIcon(recipe.getMaterial().getVariant())));
  }

  /** Clears the tool and part caches on reload */
  static void clearCache() {
    TOOLS.clear();
    PARTS.clear();
  }

  /** Item standing in for a material, same as the JEI material icon */
  private static ItemStack materialIcon(MaterialVariantId material) {
    return TinkerToolParts.repairKit.get().withMaterialForDisplay(material);
  }

  private static List<ItemStack> tools(MaterialVariant material) {
    return TOOLS.computeIfAbsent(material, mat -> RegistryHelper.getTagValueStream(BuiltInRegistries.ITEM, TinkerTags.Items.MULTIPART_TOOL)
      .filter(item -> item instanceof IModifiable)
      .map(item -> ToolBuildHandler.createSingleMaterial((IModifiable) item, mat))
      .filter(stack -> !stack.isEmpty())
      .toList());
  }

  private static List<ItemStack> parts(MaterialVariantId material) {
    return PARTS.computeIfAbsent(material, mat -> RegistryHelper.getTagValueStream(BuiltInRegistries.ITEM, TinkerTags.Items.TOOL_PARTS)
      .filter(item -> item instanceof IMaterialItem part && part.canUseMaterial(mat.getId()))
      .map(item -> ((IMaterialItem) item).withMaterialForDisplay(mat))
      .toList());
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    Font font = Minecraft.getInstance().font;
    int fluidHeight = 32;
    if (!items.isEmpty()) {
      fluidHeight = 15;
      if (fluids.isEmpty()) {
        widgets.add(TConstructEmiHelper.slot(items, 1, 8));
      } else {
        widgets.addTexture(AbstractMeltingEmiRecipe.BACKGROUND_LOC, 1, 16, 18, 20, 164, 0);
        widgets.add(TConstructEmiHelper.slot(items, 1, 18)).drawBack(false);
      }
      ItemStack leftover = recipe.getLeftover();
      if (!leftover.isEmpty()) {
        widgets.addSlot(EmiStack.of(leftover), 38, 19).drawBack(false).appendTooltip(LEFTOVER).recipeContext(this);
      }
      // craftable at the part builder, or only by casting
      boolean craftable = recipe.getMaterial().get().isCraftable();
      widgets.addTexture(AbstractMeltingEmiRecipe.BACKGROUND_LOC, 21, 20, 16, 16, craftable ? 182 : 198, 0);
      widgets.addTooltipText(List.of(craftable ? CRAFTABLE : UNCRAFTABLE), 21, 20, 16, 16);
    }
    if (!fluids.isEmpty()) {
      widgets.addTexture(AbstractMeltingEmiRecipe.BACKGROUND_LOC, 3, 1, 14, 34, 3, 3);
      widgets.add(TConstructEmiHelper.tank(fluids, 4, 2, 12, fluidHeight, 100, AbstractMeltingEmiRecipe::unitTooltip)).drawBack(false);
    }

    // material name, hovering shows its name and ID
    MaterialVariant material = recipe.getMaterial();
    widgets.addText(MaterialTooltipCache.getColoredDisplayName(material.getVariant()), 21, 1, -1, true);
    List<Component> materialTooltip = new ArrayList<>(2);
    materialTooltip.add(MaterialTooltipCache.getDisplayName(material.getVariant()));
    if (Minecraft.getInstance().options.advancedItemTooltips) {
      materialTooltip.add(Component.literal(material.getId().toString()).withStyle(ChatFormatting.DARK_GRAY));
    }
    widgets.addTooltipText(materialTooltip, 21, 0, 95, 10);

    // value for items, or the amount for fluids
    int value = recipe.getValue();
    if (value > 0) {
      widgets.addText(Component.translatable(KEY_VALUE, value), 21, 11, Color.GRAY.getRGB(), false);
      widgets.addTooltipText(List.of(VALUE_TOOLTIP), 21, 11, 111, 9);
    } else if (!fluids.isEmpty()) {
      widgets.addDrawable(21, 11, 111, 9, (graphics, mouseX, mouseY, delta) -> {
        FluidStack fluid = TConstructEmiHelper.current(fluids, FluidStack.EMPTY);
        if (!fluid.isEmpty()) {
          graphics.drawString(font, Component.translatable(KEY_AMOUNT, fluid.getAmount()), 0, 0, Color.GRAY.getRGB(), false);
        }
      });
      widgets.addTooltipText(List.of(AMOUNT_TOOLTIP), 21, 11, 111, 9);
    }

    // composite base material
    MaterialVariant input = recipe.getInput();
    if (input != null) {
      int x = 21;
      if (!items.isEmpty()) {
        x += recipe.hasLeftover() ? 36 : 18;
      }
      widgets.addSlot(EmiStack.of(materialIcon(input.getVariant())), x - 1, 19).drawBack(false)
        .appendTooltip(Component.translatable(KEY_MATERIAL, MaterialTooltipCache.getDisplayName(input.getVariant())))
        .appendTooltip(COMPOSITE);
    }

    // parts and tools made from it
    widgets.add(TConstructEmiHelper.slot(parts(material.getVariant()), 115, -1)).drawBack(false);
    widgets.add(TConstructEmiHelper.slot(tools(material), 115, 19)).drawBack(false);
  }
}
