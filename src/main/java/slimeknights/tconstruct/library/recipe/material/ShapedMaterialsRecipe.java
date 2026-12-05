package slimeknights.tconstruct.library.recipe.material;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import lombok.Getter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;
import slimeknights.mantle.recipe.helper.LoggingRecipeSerializer;
import slimeknights.tconstruct.library.materials.definition.MaterialVariantId;
import slimeknights.tconstruct.library.tools.nbt.MaterialNBT;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;
import slimeknights.tconstruct.library.tools.part.IMaterialItem;
import slimeknights.tconstruct.tables.TinkerTables;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Shaped recipe with a number of {@link slimeknights.tconstruct.library.recipe.ingredient.MaterialIngredient} and
 * {@link slimeknights.tconstruct.library.recipe.ingredient.MaterialValueIngredient} to set the materials of the result.
 */
public class ShapedMaterialsRecipe extends ShapedRecipe implements MaterialsCraftingTableRecipe {
  /** Codec for the recipe fields. Parts decode as separate copies of their key ingredients, {@link #MAP_CODEC} links them back. */
  private static final MapCodec<ShapedMaterialsRecipe> FIELDS_CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
    Recipe.CommonInfo.MAP_CODEC.forGetter(r -> r.commonInfo),
    CraftingRecipe.CraftingBookInfo.MAP_CODEC.forGetter(r -> r.bookInfo),
    ShapedRecipePattern.MAP_CODEC.forGetter(r -> r.pattern),
    ItemStackTemplate.CODEC.fieldOf("result").forGetter(r -> r.result),
    Ingredient.CODEC.listOf().fieldOf("parts").forGetter(r -> r.parts),
    Serializer.EXTRA_MATERIALS.optionalFieldOf(Serializer.EXTRA_MATERIALS_KEY, List.of()).forGetter(r -> r.extraMaterials)
  ).apply(inst, ShapedMaterialsRecipe::new));
  /**
   * Map codec for the recipe, JSON matches vanilla shaped recipes with the added parts and extra materials.
   * On 1.20.1 parts were named by key symbol, so each part was the same ingredient instance as its slots in the grid, and the
   * JEI extension finds the part slots by that identity. This format writes each part in full, so after decoding, each part is
   * swapped for the key ingredient it was written from.
   */
  public static final MapCodec<ShapedMaterialsRecipe> MAP_CODEC = new MapCodec<>() {
    @Override
    public <T> Stream<T> keys(DynamicOps<T> ops) {
      return FIELDS_CODEC.keys(ops);
    }

    @Override
    public <T> DataResult<ShapedMaterialsRecipe> decode(DynamicOps<T> ops, MapLike<T> input) {
      return FIELDS_CODEC.decode(ops, input).map(recipe -> linkParts(ops, input, recipe));
    }

    @Override
    public <T> RecordBuilder<T> encode(ShapedMaterialsRecipe recipe, DynamicOps<T> ops, RecordBuilder<T> prefix) {
      return FIELDS_CODEC.encode(recipe, ops, prefix);
    }
  };
  /**
   * Stream codec for the recipe. Like 1.20.1, each distinct ingredient is sent once and the grid slots and parts refer to it by
   * index, so parts keep sharing instances with the grid on the client.
   */
  public static final StreamCodec<RegistryFriendlyByteBuf,ShapedMaterialsRecipe> STREAM_CODEC = StreamCodec.of(ShapedMaterialsRecipe::toNetwork, ShapedMaterialsRecipe::fromNetwork);

  /** List of tool parts to search for in the final recipe */
  @Getter
  private final List<Ingredient> parts;
  /**
   * If true, a part may show up multiple times in the inputs, and all copies should match.
   * If false, only the first instance of a part is checked for each input, allowing a tool with the same part multiple times.
   */
  private final boolean checkRepeats;
  /** List of additional materials to add beyond the parts */
  @Getter
  private final List<MaterialVariantId> extraMaterials;
  /** Copy of the result, as the vanilla field is private */
  private final ItemStackTemplate result;

  public ShapedMaterialsRecipe(Recipe.CommonInfo commonInfo, CraftingRecipe.CraftingBookInfo bookInfo, ShapedRecipePattern pattern, ItemStackTemplate result, List<Ingredient> parts, List<MaterialVariantId> extraMaterials) {
    super(commonInfo, bookInfo, pattern, result);
    this.result = result;
    this.parts = parts;
    this.checkRepeats = parts.stream().unordered().distinct().count() == parts.size();
    this.extraMaterials = extraMaterials;
  }

  /** Creates a new recipe, adapter for the pre 26.1 parameter list */
  public ShapedMaterialsRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern, ItemStack result, boolean showNotification, List<Ingredient> parts, List<MaterialVariantId> extraMaterials) {
    this(new Recipe.CommonInfo(showNotification), new CraftingRecipe.CraftingBookInfo(category, group), pattern, ItemStackTemplate.fromNonEmptyStack(result), parts, extraMaterials);
  }

  /**
   * Wraps a vanilla shaped recipe, resolving the given part pattern characters into ingredients using the recipe's key.
   * Used by {@link MaterialsConsumerBuilder} during datagen.
   * @param recipe          Vanilla shaped recipe
   * @param partPattern     String of pattern symbols indicating which ingredients are parts
   * @param extraMaterials  Extra materials to add beyond the parts
   */
  public ShapedMaterialsRecipe(ShapedRecipe recipe, String partPattern, List<MaterialVariantId> extraMaterials) {
    this(new Recipe.CommonInfo(recipe.showNotification()), new CraftingRecipe.CraftingBookInfo(recipe.category(), recipe.group()), recipe.pattern, resultTemplate(recipe), resolveParts(recipe.pattern, partPattern), extraMaterials);
  }

  /**
   * Gets the result template of a shaped recipe. The vanilla field is widened by the access transformer, which avoids building
   * displays or stacks, as neither is safe during datagen.
   * @param recipe  Shaped recipe
   * @return  Result template
   */
  static ItemStackTemplate resultTemplate(ShapedRecipe recipe) {
    return recipe.result;
  }

  @Override
  public ItemStack getResultItem() {
    return result.create();
  }

  /** Resolves the part pattern symbols into ingredients using the pattern's key map */
  private static List<Ingredient> resolveParts(ShapedRecipePattern pattern, String partPattern) {
    Map<Character,Ingredient> key = pattern.data.orElseThrow(() -> new IllegalStateException("Shaped material recipe pattern is missing its key data")).key();
    List<Ingredient> parts = new ArrayList<>(partPattern.length());
    for (int i = 0; i < partPattern.length(); i++) {
      char sym = partPattern.charAt(i);
      Ingredient ingredient = key.get(sym);
      if (ingredient == null) {
        throw new IllegalArgumentException("Parts references symbol '" + sym + "' but it's not defined in the key");
      }
      parts.add(ingredient);
    }
    return List.copyOf(parts);
  }

  /** Swaps each decoded part for the key ingredient written with the same JSON, so parts share instances with the grid */
  private static <T> ShapedMaterialsRecipe linkParts(DynamicOps<T> ops, MapLike<T> input, ShapedMaterialsRecipe recipe) {
    Map<Character,Ingredient> key = recipe.pattern.data.map(ShapedRecipePattern.Data::key).orElse(null);
    T rawKey = input.get("key");
    T rawPartList = input.get("parts");
    if (key == null || rawKey == null || rawPartList == null) {
      return recipe;
    }
    List<T> rawParts = ops.getStream(rawPartList).result().map(Stream::toList).orElse(List.of());
    List<Pair<T,T>> rawEntries = ops.getMapValues(rawKey).result().map(Stream::toList).orElse(List.of());
    if (rawParts.size() != recipe.parts.size()) {
      return recipe;
    }
    List<Ingredient> parts = new ArrayList<>(rawParts.size());
    boolean linked = false;
    for (int i = 0; i < rawParts.size(); i++) {
      Ingredient part = recipe.parts.get(i);
      for (Pair<T,T> entry : rawEntries) {
        if (rawParts.get(i).equals(entry.getSecond())) {
          String symbol = ops.getStringValue(entry.getFirst()).result().orElse("");
          Ingredient keyIngredient = symbol.length() == 1 ? key.get(symbol.charAt(0)) : null;
          if (keyIngredient != null) {
            part = keyIngredient;
            linked = true;
          }
          break;
        }
      }
      parts.add(part);
    }
    if (!linked) {
      return recipe;
    }
    return new ShapedMaterialsRecipe(recipe.commonInfo, recipe.bookInfo, recipe.pattern, recipe.result, List.copyOf(parts), recipe.extraMaterials);
  }

  /** Writes the recipe to the network, see {@link #STREAM_CODEC} */
  private static void toNetwork(RegistryFriendlyByteBuf buffer, ShapedMaterialsRecipe recipe) {
    Recipe.CommonInfo.STREAM_CODEC.encode(buffer, recipe.commonInfo);
    CraftingRecipe.CraftingBookInfo.STREAM_CODEC.encode(buffer, recipe.bookInfo);
    ShapedRecipePattern pattern = recipe.pattern;
    buffer.writeVarInt(pattern.width());
    buffer.writeVarInt(pattern.height());
    // index every distinct ingredient instance, grid first, then any part not in the grid
    List<Ingredient> distinct = new ArrayList<>();
    Map<Ingredient,Integer> indices = new IdentityHashMap<>();
    Function<Ingredient,Integer> add = ingredient -> {
      distinct.add(ingredient);
      return distinct.size() - 1;
    };
    for (Optional<Ingredient> slot : pattern.ingredients()) {
      slot.ifPresent(ingredient -> indices.computeIfAbsent(ingredient, add));
    }
    for (Ingredient part : recipe.parts) {
      indices.computeIfAbsent(part, add);
    }
    buffer.writeVarInt(distinct.size());
    for (Ingredient ingredient : distinct) {
      Ingredient.CONTENTS_STREAM_CODEC.encode(buffer, ingredient);
    }
    // grid slots are 0 when empty, otherwise one more than the ingredient index
    for (Optional<Ingredient> slot : pattern.ingredients()) {
      buffer.writeVarInt(slot.map(ingredient -> indices.get(ingredient) + 1).orElse(0));
    }
    ItemStackTemplate.STREAM_CODEC.encode(buffer, recipe.result);
    buffer.writeVarInt(recipe.parts.size());
    for (Ingredient part : recipe.parts) {
      buffer.writeVarInt(indices.get(part));
    }
    Serializer.EXTRA_MATERIALS_STREAM.encode(buffer, recipe.extraMaterials);
  }

  /** Reads the recipe from the network, see {@link #STREAM_CODEC} */
  private static ShapedMaterialsRecipe fromNetwork(RegistryFriendlyByteBuf buffer) {
    Recipe.CommonInfo commonInfo = Recipe.CommonInfo.STREAM_CODEC.decode(buffer);
    CraftingRecipe.CraftingBookInfo bookInfo = CraftingRecipe.CraftingBookInfo.STREAM_CODEC.decode(buffer);
    int width = buffer.readVarInt();
    int height = buffer.readVarInt();
    int size = buffer.readVarInt();
    List<Ingredient> distinct = new ArrayList<>(size);
    for (int i = 0; i < size; i++) {
      distinct.add(Ingredient.CONTENTS_STREAM_CODEC.decode(buffer));
    }
    List<Optional<Ingredient>> ingredients = new ArrayList<>(width * height);
    for (int i = 0; i < width * height; i++) {
      int index = buffer.readVarInt();
      ingredients.add(index == 0 ? Optional.empty() : Optional.of(distinct.get(index - 1)));
    }
    ShapedRecipePattern pattern = new ShapedRecipePattern(width, height, ingredients, Optional.empty());
    ItemStackTemplate result = ItemStackTemplate.STREAM_CODEC.decode(buffer);
    int partCount = buffer.readVarInt();
    List<Ingredient> parts = new ArrayList<>(partCount);
    for (int i = 0; i < partCount; i++) {
      parts.add(distinct.get(buffer.readVarInt()));
    }
    List<MaterialVariantId> extraMaterials = Serializer.EXTRA_MATERIALS_STREAM.decode(buffer);
    return new ShapedMaterialsRecipe(commonInfo, bookInfo, pattern, result, List.copyOf(parts), extraMaterials);
  }

  @Override
  public int getPartCount() {
    return parts.size();
  }

  /**
   * Finds materials for each of the parts
   * @return Array of all matched materials. Array will have no null entries, though the array may be null if no match was found.
   */
  @Nullable
  static MaterialVariantId[] findMaterials(CraftingInput inventory, List<Ingredient> parts, int partCount, boolean checkRepeats) {
    // want one material for each
    MaterialVariantId[] materials = new MaterialVariantId[partCount];
    for (int i = 0; i < inventory.size(); i++) {
      ItemStack stack = inventory.getItem(i);
      if (!stack.isEmpty()) {
        for (int p = 0; p < partCount; p++) {
          MaterialVariantId current = materials[p];
          // if we have not found the material yet, or repeats are considered the same material, test the ingredient
          if ((current == null || checkRepeats) && parts.get(p).test(stack)) {
            MaterialVariantId matched = MaterialRecipeCache.getMaterial(stack);
            // first occurrence? thats our material
            if (current == null) {
              materials[p] = matched;
              break;
            } else if (!current.matchesVariant(matched)) {
              // if same material but different variants, just discard the variant
              if (current.getId().equals(matched.getId())) {
                materials[p] = current.getId();
                break;
              } else {
                // if different materials, no match
                return null;
              }
            }
          }
        }
      }
    }
    // ensure we found all materials needed
    for (int p = 0; p < partCount; p++) {
      if (materials[p] == null) {
        return null;
      }
    }
    return materials;
  }

  @Override
  public boolean matches(CraftingInput inventory, Level level) {
    if (!super.matches(inventory, level)) {
      return false;
    }
    // ensure all part materials matched and we found all parts
    return findMaterials(inventory, parts, parts.size(), checkRepeats) != null;
  }

  /** Common logic to this and {@link ShapedMaterialsRecipe} */
  public static void setMaterial(ItemStack stack, MaterialVariantId material, List<MaterialVariantId> extraMaterials) {
    if (extraMaterials.isEmpty() && stack.getItem() instanceof IMaterialItem materialItem) {
      materialItem.setMaterial(stack, material);
    } else {
      MaterialNBT.Builder builder = MaterialNBT.builder();
      builder.add(material);
      for (MaterialVariantId extraMaterial : extraMaterials) {
        builder.add(extraMaterial);
      }
      ToolStack.from(stack).setMaterials(builder.build());
    }
  }

  /** Sets the material for the given stack */
  @Override
  public void setMaterial(ItemStack stack, MaterialVariantId material) {
    setMaterial(stack, material, extraMaterials);
  }

  /** Assembles the item with material information */
  static ItemStack assemble(ItemStack stack, CraftingInput inventory, List<Ingredient> parts, int partCount, boolean checkRepeats, List<MaterialVariantId> extraMaterials) {
    MaterialVariantId[] materials = findMaterials(inventory, parts, partCount, checkRepeats);
    if (materials != null) {
      // if the result is a tool part, and we only have the one material, set its material
      if (materials.length == 1 && extraMaterials.isEmpty() && stack.getItem() instanceof IMaterialItem materialItem) {
        return materialItem.setMaterial(stack, materials[0]);
      }
      MaterialNBT.Builder builder = MaterialNBT.builder();
      // add each material
      for (MaterialVariantId material : materials) {
        builder.add(material);
      }
      // add extra materials
      builder.add(extraMaterials);
      ToolStack.from(stack).setMaterials(builder.build());
    }
    return stack;
  }

  @Override
  public ItemStack assemble(CraftingInput inventory) {
    return assemble(super.assemble(inventory), inventory, parts, parts.size(), checkRepeats, extraMaterials);
  }

  @SuppressWarnings({"unchecked", "rawtypes"})  // vanilla types the serializer as the parent class
  @Override
  public RecipeSerializer<ShapedRecipe> getSerializer() {
    return (RecipeSerializer) TinkerTables.shapedMaterialsRecipeSerializer.get();
  }

  /** Serializer logic, register {@link #toSerializer()} */
  public static class Serializer implements LoggingRecipeSerializer<ShapedMaterialsRecipe> {
    /** Vanilla codec for a single material variant ID, bridging the Mantle loadable string form */
    static final Codec<MaterialVariantId> MATERIAL = Codec.STRING.xmap(MaterialVariantId::parse, MaterialVariantId::toString);
    /** Codec for the list of extra materials, reused by the other material crafting recipes */
    static final Codec<List<MaterialVariantId>> EXTRA_MATERIALS = MATERIAL.listOf();
    /** Field name for the extra materials list */
    static final String EXTRA_MATERIALS_KEY = "extra_materials";
    static final StreamCodec<RegistryFriendlyByteBuf,List<MaterialVariantId>> EXTRA_MATERIALS_STREAM = MaterialVariantId.STREAM_CODEC.apply(ByteBufCodecs.list());

    @Override
    public MapCodec<ShapedMaterialsRecipe> codec() {
      return MAP_CODEC;
    }

    @Override
    public ShapedMaterialsRecipe fromNetworkSafe(RegistryFriendlyByteBuf buffer) {
      return STREAM_CODEC.decode(buffer);
    }

    @Override
    public void toNetworkSafe(RegistryFriendlyByteBuf buffer, ShapedMaterialsRecipe recipe) {
      STREAM_CODEC.encode(buffer, recipe);
    }
  }
}
