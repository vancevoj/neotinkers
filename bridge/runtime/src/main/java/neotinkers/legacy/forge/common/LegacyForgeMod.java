package neotinkers.legacy.forge.common;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Forge's {@code ForgeMod} attribute fields. Vanilla 1.21.1 took over reach, gravity and step height
 * ({@code Attributes.BLOCK_INTERACTION_RANGE}, {@code ENTITY_INTERACTION_RANGE}, {@code GRAVITY}, {@code STEP_HEIGHT}),
 * the others are NeoForge holders now. The fields keep Forge's {@code RegistryObject} shape (a {@link DeferredHolder})
 * and point at the 1.21.1 attribute with the same meaning and base value.
 */
public final class LegacyForgeMod {
    private LegacyForgeMod() {
    }

    public static final DeferredHolder<Attribute, Attribute> BLOCK_REACH = of(Attributes.BLOCK_INTERACTION_RANGE);
    public static final DeferredHolder<Attribute, Attribute> ENTITY_REACH = of(Attributes.ENTITY_INTERACTION_RANGE);
    public static final DeferredHolder<Attribute, Attribute> ENTITY_GRAVITY = of(Attributes.GRAVITY);
    public static final DeferredHolder<Attribute, Attribute> STEP_HEIGHT_ADDITION = of(Attributes.STEP_HEIGHT);
    public static final DeferredHolder<Attribute, Attribute> SWIM_SPEED = of(NeoForgeMod.SWIM_SPEED);
    public static final DeferredHolder<Attribute, Attribute> NAMETAG_DISTANCE = of(NeoForgeMod.NAMETAG_DISTANCE);

    private static DeferredHolder<Attribute, Attribute> of(Holder<Attribute> attribute) {
        return DeferredHolder.create(attribute.unwrapKey().orElseThrow());
    }

    public static final DeferredHolder<FluidType, FluidType> LAVA_TYPE = holder(NeoForgeMod.LAVA_TYPE);
    public static final DeferredHolder<FluidType, FluidType> WATER_TYPE = holder(NeoForgeMod.WATER_TYPE);

    private static <T> DeferredHolder<T, T> holder(Holder<T> holder) {
        return DeferredHolder.create(holder.unwrapKey().orElseThrow());
    }
}
