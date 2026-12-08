package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import slimeknights.mantle.recipe.crafting.ShapedRetexturedRecipe;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.materials.definition.MaterialVariantId;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.modules.capacity.OverslimeModule;
import slimeknights.tconstruct.library.recipe.ingredient.MaterialValueIngredient;
import slimeknights.tconstruct.library.recipe.material.MaterialRecipe;
import slimeknights.tconstruct.library.recipe.material.MaterialRecipeCache;
import slimeknights.tconstruct.library.recipe.material.MaterialsCraftingTableRecipe;
import slimeknights.tconstruct.library.recipe.material.ShapedMaterialRecipe;
import slimeknights.tconstruct.library.recipe.modifiers.adding.IDisplayModifierRecipe;
import slimeknights.tconstruct.library.recipe.modifiers.adding.OverslimeCraftingTableRecipe;
import slimeknights.tconstruct.library.recipe.modifiers.adding.OverslimeModifierRecipe;
import slimeknights.tconstruct.library.tools.item.IModifiableDisplay;
import slimeknights.tconstruct.library.tools.nbt.MaterialIdNBT;

import javax.annotation.Nullable;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Crafting table display for Tinkers' crafting recipes whose result depends on the inputs, the EMI version of the JEI
 * crafting extensions: material crafting (the result takes the materials shown in the part slots) and overslime.
 * Replaces EMI's own display of these recipes, which shows a plain result. Inputs follow EMI's crafting layout (9 grid
 * cells for shaped recipes, the ingredients for shapeless) so the "+" button fills crafting grids correctly.
 */
public class MaterialCraftingEmiRecipe extends EmiCraftingRecipe {
  private static final String KEY_AMOUNT = TConstruct.makeTranslationKey("recipe", "modifier.amount");
  private static final String KEY_TOOLTIP = TConstruct.makeTranslationKey("recipe", "overslime.tooltip");
  /** Largest number of material combinations shown */
  private static final int MAX_STEPS = 512;

  /** Grid in row order, 9 entries, empty for empty slots */
  private final List<List<ItemStack>> grid;
  private final List<ItemStack> result;
  /** All outputs for lookup */
  private final List<EmiStack> outputList;
  @Nullable
  private final Component text;
  private final List<Component> textTooltip;

  private MaterialCraftingEmiRecipe(ResourceLocation id, List<List<ItemStack>> grid, List<ItemStack> result, boolean shapeless, List<EmiIngredient> inputs, List<ItemStack> outputs, @Nullable Component text, List<Component> textTooltip) {
    super(inputs, result.isEmpty() ? EmiStack.EMPTY : EmiStack.of(result.get(0)), id, shapeless);
    this.grid = grid;
    this.result = result;
    this.text = text;
    this.textTooltip = textTooltip;
    List<EmiStack> outputList = new ArrayList<>(outputs.size());
    for (ItemStack output : outputs) {
      if (!output.isEmpty()) {
        outputList.add(EmiStack.of(output));
      }
    }
    this.outputList = outputList;
  }

  @Override
  public List<EmiStack> getOutputs() {
    return outputList;
  }

  /** ID for the EMI version of a crafting recipe, different from the recipe ID as EMI's own display of it is removed */
  public static ResourceLocation id(ResourceLocation recipe) {
    return TConstructEmiHelper.syntheticId("crafting", recipe, -1);
  }

  /** Places ingredient lists in the 3x3 grid, shaped by width or shapeless in row order */
  private static List<List<ItemStack>> grid(List<List<ItemStack>> inputs, int width, int height) {
    List<List<ItemStack>> grid = new ArrayList<>(9);
    for (int i = 0; i < 9; i++) {
      grid.add(List.of());
    }
    for (int i = 0; i < inputs.size(); i++) {
      int x, y;
      if (width > 0 && height > 0) {
        x = i % width;
        y = i / width;
      } else {
        x = i % 3;
        y = i / 3;
      }
      if (x < 3 && y < 3) {
        grid.set(y * 3 + x, inputs.get(i));
      }
    }
    return grid;
  }

  /** Crafting inputs in EMI's layout: the 3x3 grid in row order for shaped recipes, the ingredients for shapeless */
  private static List<EmiIngredient> craftInputs(List<Ingredient> ingredients, int width, int height) {
    List<EmiIngredient> inputs = new ArrayList<>(9);
    if (width > 0 && height > 0) {
      for (int y = 0; y < 3; y++) {
        for (int x = 0; x < 3; x++) {
          int i = y * width + x;
          inputs.add(x < width && y < height && i < ingredients.size() ? EmiIngredient.of(ingredients.get(i)) : EmiStack.EMPTY);
        }
      }
    } else {
      for (Ingredient ingredient : ingredients) {
        inputs.add(EmiIngredient.of(ingredient));
      }
    }
    return inputs;
  }

  /**
   * Display for {@link slimeknights.tconstruct.library.recipe.material.ShapedMaterialsRecipe} and
   * {@link slimeknights.tconstruct.library.recipe.material.ShapelessMaterialsRecipe}, same as JEI's MaterialsCraftingExtension.
   * @return  display, or null if a part has no items (JEI shows nothing for those)
   */
  @Nullable
  public static <T extends CraftingRecipe & MaterialsCraftingTableRecipe> MaterialCraftingEmiRecipe materials(RecipeHolder<T> holder, ItemStack plainResult) {
    T recipe = holder.value();
    List<Ingredient> ingredients = recipe.getIngredients();
    List<Ingredient> parts = recipe.getParts();
    int partCount = recipe.getPartCount();
    for (int i = 0; i < partCount; i++) {
      if (parts.get(i).getItems().length == 0) {
        return null;
      }
    }
    boolean shaped = recipe instanceof ShapedRecipe;
    int width = shaped ? ((ShapedRecipe) recipe).getWidth() : 0;
    int height = shaped ? ((ShapedRecipe) recipe).getHeight() : 0;

    // which grid slots show each part: shaped recipes share the ingredient with the part, shapeless list it once
    List<int[]> partSlots = new ArrayList<>(partCount);
    for (int p = 0; p < partCount; p++) {
      Ingredient part = parts.get(p);
      partSlots.add(shaped
        ? IntStream.range(0, ingredients.size()).filter(i -> ingredients.get(i) == part).toArray()
        : new int[] { ingredients.indexOf(part) });
    }

    List<List<ItemStack>> inputs = new ArrayList<>(ingredients.size());
    for (Ingredient ingredient : ingredients) {
      inputs.add(Arrays.asList(ingredient.getItems()));
    }
    List<ItemStack> results;
    if (partCount == 1) {
      // the result takes the material of the shown part
      List<ItemStack> partItems = Arrays.asList(parts.get(0).getItems());
      results = partItems.stream().map(item -> {
        ItemStack stack = plainResult.copy();
        recipe.setMaterial(stack, MaterialRecipeCache.getMaterial(item));
        return stack;
      }).toList();
      for (int slot : partSlots.get(0)) {
        if (slot >= 0) {
          inputs.set(slot, partItems);
        }
      }
    } else {
      // each step shows one item per part, and the result gets those materials
      int steps = 1;
      for (int p = 0; p < partCount; p++) {
        steps = Math.max(steps, parts.get(p).getItems().length);
      }
      steps = Math.min(steps, MAX_STEPS);
      List<List<ItemStack>> partSteps = new ArrayList<>(partCount);
      for (int p = 0; p < partCount; p++) {
        partSteps.add(new ArrayList<>(steps));
      }
      List<ItemStack> resultSteps = new ArrayList<>(steps);
      ItemStack display = IModifiableDisplay.getDisplayStack(plainResult);
      for (int step = 0; step < steps; step++) {
        List<MaterialVariantId> variants = new ArrayList<>(partCount + recipe.getExtraMaterials().size());
        for (int p = 0; p < partCount; p++) {
          ItemStack[] items = parts.get(p).getItems();
          ItemStack item = items[step % items.length];
          partSteps.get(p).add(item);
          variants.add(MaterialRecipeCache.getMaterial(item));
        }
        variants.addAll(recipe.getExtraMaterials());
        resultSteps.add(new MaterialIdNBT(variants).updateStack(plainResult.copy()));
      }
      for (int p = 0; p < partCount; p++) {
        for (int slot : partSlots.get(p)) {
          if (slot >= 0) {
            inputs.set(slot, partSteps.get(p));
          }
        }
      }
      results = resultSteps.isEmpty() ? List.of(display) : resultSteps;
    }
    List<ItemStack> outputs = new ArrayList<>(results);
    outputs.add(plainResult);
    return new MaterialCraftingEmiRecipe(id(holder.id()), grid(inputs, width, height), results, !shaped, craftInputs(ingredients, width, height), outputs, null, List.of());
  }

  /** Display for {@link ShapedMaterialRecipe}, same as JEI's ShapedMaterialExtension */
  @SuppressWarnings("deprecation")
  public static MaterialCraftingEmiRecipe material(RecipeHolder<ShapedMaterialRecipe> holder, ItemStack plainResult) {
    ShapedMaterialRecipe recipe = holder.value();
    MaterialValueIngredient material = recipe.getMaterial();
    List<Ingredient> ingredients = recipe.getIngredients();
    List<List<ItemStack>> inputs = new ArrayList<>(ingredients.size());
    for (Ingredient ingredient : ingredients) {
      inputs.add(Arrays.asList(ingredient.getItems()));
    }
    List<ItemStack> results = List.of(plainResult);
    if (material != null) {
      // one result per material item, so the material slots and the result cycle together
      List<ItemStack> materialItems = new ArrayList<>();
      List<ItemStack> materialResults = new ArrayList<>();
      for (MaterialRecipe materialRecipe : MaterialRecipeCache.getAllRecipes()) {
        if (material.test(materialRecipe)) {
          ItemStack stack = plainResult.copy();
          recipe.setMaterial(stack, materialRecipe.getMaterial().getVariant());
          for (ItemStack item : materialRecipe.getIngredient().getItems()) {
            materialItems.add(item);
            materialResults.add(stack);
          }
        }
      }
      if (!materialResults.isEmpty()) {
        results = materialResults;
        for (int i = 0; i < ingredients.size(); i++) {
          if (ingredients.get(i).getCustomIngredient() instanceof MaterialValueIngredient) {
            inputs.set(i, materialItems);
          }
        }
      }
    }
    List<ItemStack> outputs = new ArrayList<>(results);
    outputs.add(plainResult);
    return new MaterialCraftingEmiRecipe(id(holder.id()), grid(inputs, recipe.getWidth(), recipe.getHeight()), results, false, craftInputs(ingredients, recipe.getWidth(), recipe.getHeight()), outputs, null, List.of());
  }

  /**
   * Display for Mantle's {@link ShapedRetexturedRecipe}, same as Mantle's JEI RetexturableRecipeExtension: the slots
   * matching the texture cycle with the textured result.
   */
  public static MaterialCraftingEmiRecipe retextured(RecipeHolder<ShapedRetexturedRecipe> holder, RegistryAccess access) {
    ShapedRetexturedRecipe recipe = holder.value();
    ItemStack plainResult = recipe.getResultItem(access);
    ItemStack[] textures = recipe.getTexture().getItems();
    List<ItemStack> textureItems = Arrays.asList(textures);
    List<ItemStack> results = Arrays.stream(textures).map(stack -> recipe.getResultItem(stack.getItem(), access)).toList();
    if (results.isEmpty()) {
      results = List.of(plainResult);
    }
    List<Ingredient> ingredients = recipe.getIngredients();
    List<List<ItemStack>> inputs = new ArrayList<>(ingredients.size());
    for (Ingredient ingredient : ingredients) {
      ItemStack[] items = ingredient.getItems();
      inputs.add(!results.isEmpty() && sameItems(items, textures) ? textureItems : Arrays.asList(items));
    }
    List<ItemStack> outputs = new ArrayList<>(results);
    outputs.add(plainResult);
    return new MaterialCraftingEmiRecipe(id(holder.id()), grid(inputs, recipe.getWidth(), recipe.getHeight()), results, false, craftInputs(ingredients, recipe.getWidth(), recipe.getHeight()), outputs, null, List.of());
  }

  /** Checks if two ingredients show the same items, used to find the texture slots */
  private static boolean sameItems(ItemStack[] left, ItemStack[] right) {
    if (left.length != right.length || left.length == 0) {
      return false;
    }
    for (int i = 0; i < left.length; i++) {
      if (!ItemStack.isSameItemSameComponents(left[i], right[i])) {
        return false;
      }
    }
    return true;
  }

  /** Display for {@link OverslimeCraftingTableRecipe}, same as JEI's OverslimeRecipeExtension without a focus */
  public static MaterialCraftingEmiRecipe overslime(RecipeHolder<OverslimeCraftingTableRecipe> holder) {
    OverslimeCraftingTableRecipe recipe = holder.value();
    List<ItemStack> ingredient = List.of(recipe.getIngredient().getItems());
    List<ModifierEntry> modifiers = List.of(OverslimeModifierRecipe.RESULT);
    int restoreAmount = recipe.getRestoreAmount();
    ItemStack[] tools = recipe.getTools().getItems();
    // tools need overslime already, the result is the same tool with overslime restored
    List<ItemStack> without = Arrays.stream(tools).map(IDisplayModifierRecipe.MAP_TOOL_STACK_FOR_RENDERING)
      .map(stack -> IDisplayModifierRecipe.withModifiers(stack, 1, modifiers)).toList();
    List<ItemStack> with = Arrays.stream(tools).map(IDisplayModifierRecipe.MAP_TOOL_STACK_FOR_RENDERING)
      .map(stack -> IDisplayModifierRecipe.withModifiers(stack, 1, modifiers, data -> OverslimeModule.INSTANCE.setAmountRaw(data, restoreAmount))).toList();
    // inputs are the real ingredients so the "+" button finds any tool, the grid shows the tools with overslime
    // the result is display only, as in JEI
    List<EmiIngredient> inputs = List.of(EmiIngredient.of(recipe.getTools()), EmiIngredient.of(recipe.getIngredient()));
    return new MaterialCraftingEmiRecipe(id(holder.id()), grid(List.of(without, ingredient), 0, 0), with, true, inputs, List.of(),
      Component.translatable(KEY_AMOUNT, restoreAmount), List.of(Component.translatable(KEY_TOOLTIP, restoreAmount)));
  }

  @Override
  public void addWidgets(WidgetHolder widgets) {
    // narrow shaped recipes are drawn centered, same as EMI's crafting recipes
    int offset = 0;
    if (!shapeless) {
      if (canFit(1, 3)) {
        offset -= 1;
      }
      if (canFit(3, 1)) {
        offset -= 3;
      }
    }
    for (int i = 0; i < 9; i++) {
      int index = i + offset;
      widgets.add(TConstructEmiHelper.slot(index >= 0 && index < 9 ? grid.get(index) : List.of(), (i % 3) * 18, (i / 3) * 18));
    }
    widgets.addTexture(EmiTexture.EMPTY_ARROW, 60, 18);
    if (shapeless) {
      widgets.addTexture(EmiTexture.SHAPELESS, 97, 0);
    }
    widgets.add(TConstructEmiHelper.slot(result, 92, 14)).large(true).recipeContext(this);
    if (text != null) {
      widgets.addText(text, 60, 44, Color.GRAY.getRGB(), false);
      if (!textTooltip.isEmpty()) {
        widgets.addTooltipText(textTooltip, 60, 44, 57, 9);
      }
    }
  }
}
