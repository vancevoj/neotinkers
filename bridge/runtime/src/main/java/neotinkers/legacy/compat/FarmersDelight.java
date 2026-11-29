package neotinkers.legacy.compat;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;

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
}
