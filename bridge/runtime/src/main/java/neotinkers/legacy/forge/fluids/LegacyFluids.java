package neotinkers.legacy.forge.fluids;

import neotinkers.legacy.mc.LegacyContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** Forge fluid NBT methods: 1.21.1 needs the registries, which the legacy calls do not pass. */
public final class LegacyFluids {
    private LegacyFluids() {
    }

    /** {@code FluidTank.writeToNBT(tag)} */
    public static CompoundTag writeTank(FluidTank tank, CompoundTag tag) {
        return tank.writeToNBT(LegacyContext.registries(), tag);
    }

    /** {@code FluidTank.readFromNBT(tag)} */
    public static FluidTank readTank(FluidTank tank, CompoundTag tag) {
        return tank.readFromNBT(LegacyContext.registries(), tag);
    }

    /** {@code FluidStack.writeToNBT(tag)}: writes the stack into the tag and returns it (an empty stack writes nothing). */
    public static CompoundTag writeStack(FluidStack stack, CompoundTag tag) {
        if (!stack.isEmpty()) {
            stack.save(LegacyContext.registries(), tag);
        }
        return tag;
    }

    /** {@code FluidStack.loadFluidStackFromNBT(tag)}: the 1.21.1 format, or Forge's FluidName/Amount of older saves. */
    public static FluidStack loadStack(CompoundTag tag) {
        if (tag == null) {
            return FluidStack.EMPTY;
        }
        if (tag.contains("FluidName")) {
            Fluid fluid = BuiltInRegistries.FLUID.get(ResourceLocation.tryParse(tag.getString("FluidName")));
            FluidStack stack = new FluidStack(fluid, tag.getInt("Amount"));
            if (!stack.isEmpty() && tag.contains("Tag")) {
                stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag.getCompound("Tag")));
            }
            return stack;
        }
        return tag.contains("id") ? FluidStack.parseOptional(LegacyContext.registries(), tag) : FluidStack.EMPTY;
    }

    /** {@code new FluidStack(fluid, amount, tag)}: the tag goes to custom data. */
    public static FluidStack fluidStack(Fluid fluid, int amount, CompoundTag tag) {
        FluidStack stack = new FluidStack(fluid, amount);
        if (tag != null && !stack.isEmpty()) {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
        return stack;
    }
}
