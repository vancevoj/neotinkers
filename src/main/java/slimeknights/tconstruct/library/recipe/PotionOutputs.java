package slimeknights.tconstruct.library.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.mantle.data.loadable.common.NBTLoadable;
import slimeknights.mantle.data.loadable.record.RecordLoadable;
import slimeknights.mantle.recipe.helper.FluidOutput;
import slimeknights.mantle.recipe.helper.ItemOutput;
import slimeknights.mantle.util.typed.TypedMap;
import slimeknights.tconstruct.library.utils.LegacyData;

import javax.annotation.Nullable;

/**
 * Recipe outputs that keep their potion. Neo Mantle on 1.21.1 keeps the NBT of a recipe output as custom data, and drops it for fluid
 * tag outputs, so outputs written the 1.20.1 way ({@code "nbt": {"Potion": "minecraft:water"}}) came out as Uncraftable Potion.
 * <p>
 * These wrap Mantle's loadables. JSON and recipe packets keep Mantle's format with the potion in the NBT, so they read the same on
 * older Neo Tinkers' versions, while the loaded output holds the potion in the potion contents component.
 */
public final class PotionOutputs {
  private PotionOutputs() {}

  /** Item output with a count of 1, for casting results */
  public static final RecordLoadable<ItemOutput> ITEM = new ItemLoadable(ItemOutput.Loadable.REQUIRED_ITEM);
  /** Fluid output that may not be empty, for entity melting results */
  public static final RecordLoadable<FluidOutput> FLUID = new FluidLoadable(FluidOutput.Loadable.REQUIRED);

  /** Creates an item output from a stack with potion contents, which {@link #ITEM} writes to JSON with the potion in the NBT */
  public static ItemOutput item(ItemStack stack) {
    return new PotionItem(stack);
  }


  /* Outputs */

  /** Item output from a stack with its potion in the potion contents component */
  private static class PotionItem extends ItemOutput {
    private final ItemStack stack;

    private PotionItem(ItemStack stack) {
      this.stack = stack;
    }

    @Override
    public ItemStack get() {
      return stack;
    }

    @Override
    public int getCount() {
      return stack.getCount();
    }

    @Override
    public JsonElement serialize(boolean writeCount) {
      return ItemOutput.fromStack(LegacyData.potionToRecipeNbt(stack)).serialize(writeCount);
    }
  }

  /** Fluid output from a stack with its potion in the potion contents component */
  private static class PotionFluid extends FluidOutput {
    private final FluidStack stack;

    private PotionFluid(FluidStack stack) {
      this.stack = stack;
    }

    @Override
    public FluidStack get() {
      return stack;
    }

    @Override
    public int getAmount() {
      return stack.getAmount();
    }

    @Override
    public void serialize(JsonObject json) {
      FluidOutput.fromStack(LegacyData.potionToRecipeNbt(stack)).serialize(json);
    }
  }

  /** Fluid tag output with NBT. Mantle's tag output reads and writes the NBT but leaves it off the fluid. */
  private static class TagWithNbt extends FluidOutput {
    /** Mantle's tag output, which picks the fluid and writes the JSON */
    private final FluidOutput tag;
    private final CompoundTag nbt;
    @Nullable
    private FluidStack cachedResult;

    private TagWithNbt(FluidOutput tag, CompoundTag nbt) {
      this.tag = tag;
      this.nbt = nbt;
    }

    @Override
    public FluidStack get() {
      if (cachedResult == null) {
        FluidStack fluid = tag.get();
        // same as Mantle, do not cache an empty tag preference, tags may not be loaded yet
        if (fluid.isEmpty()) {
          return FluidStack.EMPTY;
        }
        cachedResult = LegacyData.withRecipeNbt(fluid, nbt);
      }
      return cachedResult;
    }

    @Override
    public int getAmount() {
      return tag.getAmount();
    }

    @Override
    public void serialize(JsonObject json) {
      tag.serialize(json);
    }
  }


  /* Loadables */

  /** Wraps Mantle's item output loadable */
  private record ItemLoadable(ItemOutput.Loadable base) implements RecordLoadable<ItemOutput> {
    /** Moves the potion of a stack output from its NBT to the potion contents component */
    private static ItemOutput fromNbt(ItemOutput output) {
      ItemStack stack = output.get();
      ItemStack moved = LegacyData.potionFromRecipeNbt(stack);
      return moved == stack ? output : new PotionItem(moved);
    }

    /** Puts the potion back into the NBT for Mantle to write */
    private static ItemOutput toNbt(ItemOutput output) {
      return output instanceof PotionItem potion ? ItemOutput.fromStack(LegacyData.potionToRecipeNbt(potion.stack)) : output;
    }

    @Override
    public ItemOutput deserialize(JsonObject json, TypedMap context) {
      ItemOutput output = base.deserialize(json, context);
      // tag outputs cannot be resolved while recipes load
      return json.has("tag") ? output : fromNbt(output);
    }

    @Override
    public ItemOutput convert(JsonElement element, String key, TypedMap context) {
      // a plain item ID has no NBT
      if (element.isJsonPrimitive()) {
        return base.convert(element, key, context);
      }
      return RecordLoadable.super.convert(element, key, context);
    }

    @Override
    public void serialize(ItemOutput output, JsonObject json) {
      base.serialize(toNbt(output), json);
    }

    @Override
    public JsonElement serialize(ItemOutput output) {
      return base.serialize(toNbt(output));
    }

    @Override
    public ItemOutput decode(FriendlyByteBuf buffer, TypedMap context) {
      // packets always hold the resolved stack
      return fromNbt(base.decode(buffer, context));
    }

    @Override
    public void encode(FriendlyByteBuf buffer, ItemOutput output) {
      base.encode(buffer, toNbt(output));
    }
  }

  /** Wraps Mantle's fluid output loadable */
  private record FluidLoadable(FluidOutput.Loadable base) implements RecordLoadable<FluidOutput> {
    /** Moves the potion of a stack output from its NBT to the potion contents component */
    private static FluidOutput fromNbt(FluidOutput output) {
      FluidStack stack = output.get();
      FluidStack moved = LegacyData.potionFromRecipeNbt(stack);
      return moved == stack ? output : new PotionFluid(moved);
    }

    @Override
    public FluidOutput deserialize(JsonObject json, TypedMap context) {
      FluidOutput output = base.deserialize(json, context);
      if (json.has("tag")) {
        CompoundTag nbt = NBTLoadable.ALLOW_STRING.getOrDefault(json, "nbt", null);
        return nbt == null || nbt.isEmpty() ? output : new TagWithNbt(output, nbt);
      }
      return fromNbt(output);
    }

    @Override
    public void serialize(FluidOutput output, JsonObject json) {
      // tag outputs cannot be resolved in datagen, so only stack outputs change here
      if (output instanceof TagWithNbt tag) {
        output = tag.tag;
      } else if (output instanceof PotionFluid potion) {
        output = FluidOutput.fromStack(LegacyData.potionToRecipeNbt(potion.stack));
      }
      base.serialize(output, json);
    }

    @Override
    public FluidOutput decode(FriendlyByteBuf buffer, TypedMap context) {
      // packets always hold the resolved stack
      return fromNbt(base.decode(buffer, context));
    }

    @Override
    public void encode(FriendlyByteBuf buffer, FluidOutput output) {
      // Mantle writes the resolved stack, with only custom data as NBT
      FluidStack stack = output.get();
      FluidStack legacy = LegacyData.potionToRecipeNbt(stack);
      base.encode(buffer, legacy == stack ? output : FluidOutput.fromStack(legacy));
    }
  }
}
