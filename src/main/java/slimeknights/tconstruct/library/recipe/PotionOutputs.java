package slimeknights.tconstruct.library.recipe;

import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.mantle.data.loadable.common.NBTLoadable;
import slimeknights.mantle.data.loadable.record.RecordLoadable;
import slimeknights.mantle.recipe.helper.FluidOutput;
import slimeknights.mantle.util.typed.TypedMap;
import slimeknights.tconstruct.library.utils.LegacyData;

import javax.annotation.Nullable;

/**
 * Fluid recipe outputs that keep their potion. Neo Mantle drops the NBT of fluid tag outputs, and its recipe packets only carry custom
 * data, so entity melting written the 1.20.1 way ({@code "nbt": {"Potion": "minecraft:leaping"}}) gave potion fluid without a potion.
 * <p>
 * This wraps Mantle's loadable. JSON and recipe packets keep Mantle's format with the potion in the NBT, so they read the same on
 * older Neo Tinkers' versions, while the loaded output holds the potion in the potion contents component.
 */
public final class PotionOutputs {
  private PotionOutputs() {}

  /** Fluid output that may not be empty, for entity melting results */
  public static final RecordLoadable<FluidOutput> FLUID = new FluidLoadable(FluidOutput.Loadable.REQUIRED);


  /* Outputs */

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
      // created on first use, fluid components are bound only after data loads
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


  /* Loadable */

  /** Wraps Mantle's fluid output loadable */
  private record FluidLoadable(FluidOutput.Loadable base) implements RecordLoadable<FluidOutput> {
    /** Moves the potion of a decoded stack from its NBT to the potion contents component */
    private static FluidOutput fromNbt(FluidOutput output) {
      FluidStack stack = output.get();
      FluidStack moved = LegacyData.potionFromRecipeNbt(stack);
      return moved == stack ? output : new PotionFluid(moved);
    }

    @Override
    public FluidOutput deserialize(JsonObject json, TypedMap context) {
      FluidOutput output = base.deserialize(json, context);
      // stack outputs keep their NBT as custom data and cannot be created while recipes load, they are left as Mantle reads them
      if (json.has("tag")) {
        CompoundTag nbt = NBTLoadable.ALLOW_STRING.getOrDefault(json, "nbt", null);
        return nbt == null || nbt.isEmpty() ? output : new TagWithNbt(output, nbt);
      }
      return output;
    }

    @Override
    public void serialize(FluidOutput output, JsonObject json) {
      // tag outputs cannot be resolved in datagen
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
