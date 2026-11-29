package neotinkers.legacy.forge.common;

import neotinkers.legacy.mc.LegacyContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.common.conditions.AndCondition;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.OrCondition;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import javax.annotation.Nullable;
import java.util.List;

/** Forge members whose shape changed in NeoForge 21.1: item handler NBT, fluid stacks, condition constructors. */
public final class LegacyForgeMisc {
    private LegacyForgeMisc() {
    }

    public static CompoundTag serializeNBT(ItemStackHandler handler) {
        return handler.serializeNBT(LegacyContext.registries());
    }

    public static void deserializeNBT(ItemStackHandler handler, CompoundTag tag) {
        handler.deserializeNBT(LegacyContext.registries(), tag);
    }

    public static FluidStack fluidStack(FluidStack stack, int amount) {
        return stack.copyWithAmount(amount);
    }

    /** Fluid NBT became components; custom data is where other NBT lives now */
    @Nullable
    public static CompoundTag getTag(FluidStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : data.copyTag();
    }

    public static OrCondition orCondition(ICondition[] conditions) {
        return new OrCondition(List.of(conditions));
    }

    public static AndCondition andCondition(ICondition[] conditions) {
        return new AndCondition(List.of(conditions));
    }

    /** {@code INBTSerializable.serializeNBT()}: NeoForge's takes the registries */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.nbt.Tag serializeNBT(net.neoforged.neoforge.common.util.INBTSerializable s) {
        return s.serializeNBT(neotinkers.legacy.mc.LegacyContext.registries());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void deserializeNBT(net.neoforged.neoforge.common.util.INBTSerializable s, net.minecraft.nbt.Tag tag) {
        s.deserializeNBT(neotinkers.legacy.mc.LegacyContext.registries(), tag);
    }

    /** Mantle 1.20.1 {@code RegistrationHelper.handleMissingMappings}: NeoForge never fires the event, nothing to remap. */
    public static void handleMissingMappings(neotinkers.legacy.forge.registries.MissingMappingsEvent event, String modId,
                                             net.minecraft.resources.ResourceKey<?> registry, java.util.function.Function<String, ?> mapper) {
    }
}
