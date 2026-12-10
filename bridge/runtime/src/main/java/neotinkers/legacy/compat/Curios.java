package neotinkers.legacy.compat;

import neotinkers.legacy.forge.common.util.LazyOptional;
import net.minecraft.world.entity.LivingEntity;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

/**
 * Curios API members whose shape changed between Curios 5 on 1.20.1 and Curios 9 on 1.21.1. Reached by reflection, so
 * this class needs nothing from Curios.
 */
public final class Curios {
    private static volatile Method getCuriosInventory;

    private Curios() {
    }

    /** {@code CuriosApi.getCuriosInventory(entity)}: a LazyOptional on 1.20.1, an Optional on 1.21.1 */
    public static LazyOptional<Object> getCuriosInventory(LivingEntity entity) {
        try {
            Method m = getCuriosInventory;
            if (m == null) {
                Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi", true, Curios.class.getClassLoader());
                m = api.getMethod("getCuriosInventory", LivingEntity.class);
                getCuriosInventory = m;
            }
            Optional<?> inventory = (Optional<?>) m.invoke(null, entity);
            if (inventory.isEmpty()) {
                return LazyOptional.empty();
            }
            Object handler = inventory.get();
            return LazyOptional.of(() -> handler);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Curios has no getCuriosInventory(LivingEntity)", e);
        }
    }

    /**
     * {@code CuriosApi.getSlotUuid(slotContext)}, gone in Curios 9 (slots are named by id): the same UUID Curios 5 made,
     * from the slot's identifier and index.
     */
    public static UUID getSlotUuid(Object slotContext) {
        try {
            Object identifier = slotContext.getClass().getMethod("identifier").invoke(slotContext);
            Object index = slotContext.getClass().getMethod("index").invoke(slotContext);
            return UUID.nameUUIDFromBytes((identifier + "" + index).getBytes(StandardCharsets.UTF_8));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("not a Curios slot context: " + slotContext, e);
        }
    }

    private static LazyOptional<Object> lazy(Object optional) {
        Optional<?> o = (Optional<?>) optional;
        if (o == null || o.isEmpty()) {
            return LazyOptional.empty();
        }
        Object value = o.get();
        return LazyOptional.of(() -> value);
    }

    /** 1.20.1 slot modifiers were named by UUID, Curios 9 names them by id: the same id for the same UUID */
    static net.minecraft.resources.ResourceLocation modifierId(UUID uuid) {
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("neotinkers_legacy", uuid.toString());
    }

    /** {@code CuriosApi.getCuriosHelper().getCuriosHandler(entity)}: a LazyOptional on 1.20.1, an Optional in Curios 9 */
    public static LazyOptional<Object> getCuriosHandler(Object helper, LivingEntity entity) {
        try {
            return lazy(helper.getClass().getMethod("getCuriosHandler", LivingEntity.class).invoke(helper, entity));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Curios helper has no getCuriosHandler(LivingEntity)", e);
        }
    }

    /** Curios 5 {@code CuriosApi.getCuriosHelper().getEquippedCurios(entity)}: Curios 9 has it on the entity's curios inventory */
    public static LazyOptional<Object> getEquippedCurios(Object helper, LivingEntity entity) {
        try {
            Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi", true, Curios.class.getClassLoader());
            java.util.Optional<?> inventory = (java.util.Optional<?>) api.getMethod("getCuriosInventory", LivingEntity.class).invoke(null, entity);
            if (inventory.isEmpty()) {
                return lazy(java.util.Optional.empty());
            }
            Class<?> handler = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler", true, Curios.class.getClassLoader());
            return lazy(java.util.Optional.ofNullable(handler.getMethod("getEquippedCurios").invoke(inventory.get())));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Curios has no equipped curios", e);
        }
    }

    /** {@code CuriosApi.getCurio(stack)} */
    public static LazyOptional<Object> getCurio(net.minecraft.world.item.ItemStack stack) {
        try {
            Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi", true, Curios.class.getClassLoader());
            return lazy(api.getMethod("getCurio", net.minecraft.world.item.ItemStack.class).invoke(null, stack));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Curios has no getCurio(ItemStack)", e);
        }
    }

    /**
     * {@code stacksHandler.removeModifier(uuid)}: by id in Curios 9. The modifier was made from the same UUID through the
     * 1.20.1 {@code AttributeModifier} constructor, which names it {@link neotinkers.legacy.mc.LegacyAttributes#id(UUID)}.
     */
    public static void removeStacksModifier(Object stacksHandler, UUID uuid) {
        try {
            stacksHandler.getClass().getMethod("removeModifier", net.minecraft.resources.ResourceLocation.class)
                    .invoke(stacksHandler, neotinkers.legacy.mc.LegacyAttributes.id(uuid));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Curios stacks handler has no removeModifier(ResourceLocation)", e);
        }
    }

    /** {@code handler.removeSlotModifier(slot, uuid)}: by id in Curios 9 */
    public static void removeSlotModifier(Object handler, String slot, UUID uuid) {
        try {
            handler.getClass().getMethod("removeSlotModifier", String.class, net.minecraft.resources.ResourceLocation.class).invoke(handler, slot, modifierId(uuid));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Curios handler has no removeSlotModifier(String, ResourceLocation)", e);
        }
    }

    /**
     * {@code helper.addSlotModifier(map, slot, uuid, amount, operation)}: Curios 9 adds the slot attribute modifier to a
     * map keyed by attribute holders; it is copied into the 1.20.1 map keyed by attributes.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addSlotModifier(Object helper, com.google.common.collect.Multimap map, String slot, UUID uuid, double amount,
                                       net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation operation) {
        try {
            Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi", true, Curios.class.getClassLoader());
            com.google.common.collect.Multimap holders = com.google.common.collect.LinkedHashMultimap.create();
            api.getMethod("addSlotModifier", com.google.common.collect.Multimap.class, String.class, net.minecraft.resources.ResourceLocation.class,
                    double.class, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.class).invoke(null, holders, slot, modifierId(uuid), amount, operation);
            // registered attributes go in as attributes (the 1.20.1 map type); Curios' own slot attributes keep their holder
            holders.forEach((k, v) -> map.put(k instanceof net.minecraft.core.Holder.Reference<?> h ? h.value() : k, v));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Curios has no addSlotModifier(Multimap, String, ResourceLocation, double, Operation)", e);
        }
    }

    /** The UUID Curios 5 handed to getAttributeModifiers for a slot */
    public static UUID slotUuid(top.theillusivec4.curios.api.SlotContext slotContext) {
        return getSlotUuid(slotContext);
    }

    /** A 1.20.1 slot modifier UUID as Curios 9's modifier id */
    public static net.minecraft.resources.ResourceLocation modifierIdOf(UUID uuid) {
        return modifierId(uuid);
    }

    /** 1.20.1 curio modifiers keyed by attribute, as Curios 9 wants them (keyed by attribute holder) */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static com.google.common.collect.Multimap toHolderModifiers(com.google.common.collect.Multimap modifiers) {
        com.google.common.collect.Multimap out = com.google.common.collect.LinkedHashMultimap.create();
        if (modifiers != null) {
            modifiers.forEach((k, v) -> out.put(k instanceof net.minecraft.world.entity.ai.attributes.Attribute a ? neotinkers.legacy.mc.LegacyAttributes.holder(a) : k, v));
        }
        return out;
    }

    /** Curios 9 curio modifiers keyed by holder, for a 1.20.1 super call (keyed by attribute) */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static com.google.common.collect.Multimap toAttributeModifiers(com.google.common.collect.Multimap modifiers) {
        com.google.common.collect.Multimap out = com.google.common.collect.LinkedHashMultimap.create();
        if (modifiers != null) {
            modifiers.forEach((k, v) -> out.put(k instanceof net.minecraft.core.Holder.Reference<?> h ? h.value() : k, v));
        }
        return out;
    }

    /** Curios 5's {@code CuriosCapability.INVENTORY}: a legacy capability resolving to the entity's curios inventory */
    private static volatile neotinkers.legacy.forge.common.capabilities.Capability<Object> inventory;

    public static neotinkers.legacy.forge.common.capabilities.Capability<Object> inventoryCapability() {
        if (inventory == null) {
            inventory = neotinkers.legacy.forge.common.capabilities.Capability.forEntity(
                    "top.theillusivec4.curios.api.type.capability.ICuriosItemHandler",
                    e -> e instanceof LivingEntity living ? getCuriosInventory(living).resolve().orElse(null) : null);
        }
        return inventory;
    }

    /** the damage source of a Curios 9 looting query, as Curios 5 passed it */
    public static net.minecraft.world.damagesource.DamageSource lootDamageSource(net.minecraft.world.level.storage.loot.LootContext context) {
        return context == null ? null : context.getParamOrNull(net.minecraft.world.level.storage.loot.parameters.LootContextParams.DAMAGE_SOURCE);
    }

    /** the killed entity of a Curios 9 looting query */
    public static LivingEntity lootTarget(net.minecraft.world.level.storage.loot.LootContext context) {
        return context != null && context.getParamOrNull(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY) instanceof LivingEntity l ? l : null;
    }

    /** the looting level before curios, as Curios 5 passed it: the killer's own Looting */
    public static int lootBaseLooting(net.minecraft.world.level.storage.loot.LootContext context) {
        if (context == null || !(context.getParamOrNull(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ATTACKING_ENTITY) instanceof LivingEntity killer)) {
            return 0;
        }
        return killer.level().registryAccess().lookup(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .flatMap(r -> r.get(net.minecraft.world.item.enchantment.Enchantments.LOOTING))
                .map(h -> net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(h, killer)).orElse(0);
    }
}
