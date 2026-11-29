package neotinkers.legacy.compat;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Consumer;

/**
 * Farmer's Delight registry objects that were {@code RegistryObject} fields on 1.20.1 and are plain {@code Holder}
 * fields on 1.21.1. Looked up by ID, so this class needs nothing from Farmer's Delight itself.
 */
public final class FarmersDelight {
    private FarmersDelight() {
    }

    public static final DeferredHolder<MobEffect, MobEffect> COMFORT = effect("comfort");
    public static final DeferredHolder<MobEffect, MobEffect> NOURISHMENT = effect("nourishment");

    private static DeferredHolder<MobEffect, MobEffect> effect(String name) {
        return DeferredHolder.create(Registries.MOB_EFFECT, ResourceLocation.fromNamespaceAndPath("farmersdelight", name));
    }

    /** Removed from Farmer's Delight's ItemUtils in 1.21.1 */
    public static boolean isInventoryEmpty(IItemHandler handler) {
        for (int i = 0; i < handler.getSlots(); i++) {
            if (!handler.getStackInSlot(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static Method foodTooltip;

    /** 1.21.1 takes a line consumer and the tick rate (reached by reflection: this class needs nothing from Farmer's Delight) */
    @SuppressWarnings("unchecked")
    public static void addFoodEffectTooltip(ItemStack stack, List<?> lines, float durationFactor) {
        try {
            if (foodTooltip == null) {
                foodTooltip = Class.forName("vectorwing.farmersdelight.common.utility.TextUtils")
                        .getMethod("addFoodEffectTooltip", ItemStack.class, Consumer.class, float.class, float.class);
            }
            Consumer<Component> add = line -> ((List<Component>) lines).add(line);
            foodTooltip.invoke(null, stack, add, durationFactor, 20f);
        } catch (ReflectiveOperationException e) {
            // tooltip only
        }
    }
}
