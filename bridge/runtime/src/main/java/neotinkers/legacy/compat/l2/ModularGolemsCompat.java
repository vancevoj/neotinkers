package neotinkers.legacy.compat.l2;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import com.tterrag.registrate.util.entry.RegistryEntry;
import dev.xkmc.l2core.init.reg.registrate.L2Registrate;
import dev.xkmc.modulargolems.content.item.data.GolemUpgrade;
import dev.xkmc.modulargolems.content.item.golem.GolemHolder;
import dev.xkmc.modulargolems.init.advancement.GolemEquipTrigger;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * Modular Golems 2 (1.20.1) calls whose Modular Golems 3 (1.21.1) twin changed shape. Golem upgrades were a list of upgrade
 * items and are a {@link GolemUpgrade} (the items plus extra slots) now; the extra slots of the golem a 1.20.1 addon last read
 * its upgrades from are kept for the upgrade lists it builds from them (a slime golem splitting into smaller ones).
 */
public final class ModularGolemsCompat {
    private static final ThreadLocal<Integer> EXTRA_SLOTS = ThreadLocal.withInitial(() -> 0);
    private static final Map<String, Method> METHODS = new ConcurrentHashMap<>();
    private static EnumMap<EquipmentSlot, UUID> equipmentUuids;

    private ModularGolemsCompat() {
    }

    private static Method method(Class<?> owner, String name, Class<?>... args) {
        return METHODS.computeIfAbsent(owner.getName() + "." + name + args.length, k -> {
            for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
                try {
                    Method m = c.getDeclaredMethod(name, args);
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException ignored) {
                    // up the hierarchy
                }
            }
            throw new IllegalStateException("Modular Golems has no " + owner.getName() + "." + name);
        });
    }

    private static Object call(Object target, String name, Class<?>[] types, Object... args) {
        try {
            return method(target.getClass(), name, types).invoke(target, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Modular Golems call " + name + " failed", e);
        }
    }

    /* Upgrades */

    /** Converter: the upgrade items of a golem upgrade, as the 1.20.1 list */
    public static ArrayList<?> upgradeItems(GolemUpgrade upgrade) {
        EXTRA_SLOTS.set(upgrade.extraSlot());
        return new ArrayList<>(upgrade.upgrades());
    }

    /** Converter: a 1.20.1 upgrade list as a golem upgrade, with the extra slots of the golem it came from */
    @SuppressWarnings("unchecked")
    public static GolemUpgrade toUpgrade(ArrayList<?> upgrades) {
        ArrayList<Item> items = new ArrayList<>();
        for (Object o : upgrades) {
            if (o instanceof Item item) {
                items.add(item);
            } else if (o instanceof net.minecraft.world.level.ItemLike like) {
                items.add(like.asItem());
            }
        }
        return new GolemUpgrade(EXTRA_SLOTS.get(), items);
    }

    /** {@code golem.getUpgrades()}: the upgrade items */
    public static ArrayList<?> getUpgrades(Object golem) {
        return upgradeItems((GolemUpgrade) call(golem, "getUpgrades", new Class<?>[0]));
    }

    /** {@code golem.updateAttributes(materials, upgrades, owner)} */
    public static void updateAttributes(Object golem, ArrayList<?> materials, ArrayList<?> upgrades, UUID owner) {
        call(golem, "updateAttributes", new Class<?>[] {ArrayList.class, GolemUpgrade.class, UUID.class}, materials, toUpgrade(upgrades), owner);
    }

    /** {@code holder.getRemaining(materials, upgrades)}: slots left */
    public static int getRemaining(Object holder, ArrayList<?> materials, ArrayList<?> upgrades) {
        return (Integer) call(holder, "getRemaining", new Class<?>[] {ArrayList.class, GolemUpgrade.class}, materials, toUpgrade(upgrades));
    }

    /* Registration */

    /** {@code new GolemHolder(properties, golemType)}: Modular Golems 3 takes the type as an L2 value */
    public static GolemHolder golemHolder(Item.Properties properties, RegistryEntry<?, ?> type) {
        try {
            Class<?> valClass = Class.forName("dev.xkmc.l2core.init.reg.simple.Val$Registrate", true, ModularGolemsCompat.class.getClassLoader());
            Object val = valClass.getConstructor(RegistryEntry.class).newInstance(type);
            Class<?> holderClass = Class.forName("dev.xkmc.modulargolems.content.item.golem.GolemHolder", true, ModularGolemsCompat.class.getClassLoader());
            Class<?> valInterface = Class.forName("dev.xkmc.l2core.init.reg.simple.Val", true, ModularGolemsCompat.class.getClassLoader());
            return (GolemHolder) holderClass.getConstructor(Item.Properties.class, valInterface).newInstance(properties, val);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not make a Modular Golems golem holder", e);
        }
    }

    /**
     * {@code new RegistryInstance(supplier, key)} of L2 Library 2: Modular Golems' own instance for its registries (golem
     * types, stat types, modifiers), else one over the registry of that key.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static L2Registrate.RegistryInstance<?> registryInstance(Supplier<?> supplier, ResourceKey<? extends Registry<?>> key) {
        try {
            Class<?> types = Class.forName("dev.xkmc.modulargolems.init.registrate.GolemTypes", true, ModularGolemsCompat.class.getClassLoader());
            for (java.lang.reflect.Field f : types.getFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.get(null) instanceof L2Registrate.RegistryInstance<?> instance && key.equals(instance.key())) {
                    return instance;
                }
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            // no Modular Golems: fall through
        }
        Registry<?> registry = BuiltInRegistries.REGISTRY.get(key.location());
        return new L2Registrate.RegistryInstance(registry, key);
    }

    /**
     * {@code new GolemStatType(attribute, kind, filter)}: Modular Golems 2 took a supplier of the attribute, Modular Golems 3 a
     * supplier of its holder (same erased signature, so without this the stat's tooltip and attribute casts fail).
     */
    public static dev.xkmc.modulargolems.content.core.GolemStatType statType(Supplier<?> attribute, dev.xkmc.modulargolems.content.core.GolemStatType.Kind kind,
                                                                             dev.xkmc.modulargolems.content.core.StatFilterType type) {
        return new dev.xkmc.modulargolems.content.core.GolemStatType(attributeHolder(attribute), kind, type);
    }

    public static dev.xkmc.modulargolems.content.core.GolemStatType statType(Supplier<?> attribute, dev.xkmc.modulargolems.content.core.GolemStatType.Kind kind,
                                                                             dev.xkmc.modulargolems.content.core.StatFilterType type, boolean noTooltip) {
        return new dev.xkmc.modulargolems.content.core.GolemStatType(attributeHolder(attribute), kind, type, noTooltip);
    }

    /** A supplier of an attribute (or of its holder) as a supplier of the holder */
    @SuppressWarnings("unchecked")
    private static Supplier<Holder<Attribute>> attributeHolder(Supplier<?> attribute) {
        return () -> {
            Object value = attribute.get();
            return value instanceof Holder<?> h ? (Holder<Attribute>) h : neotinkers.legacy.mc.LegacyAttributes.holder((Attribute) value);
        };
    }

    /** {@code GolemTriggers.EQUIP}: an L2 value in Modular Golems 3 */
    public static GolemEquipTrigger equipTrigger() {
        try {
            Class<?> triggers = Class.forName("dev.xkmc.modulargolems.init.advancement.GolemTriggers", true, ModularGolemsCompat.class.getClassLoader());
            return (GolemEquipTrigger) ((Supplier<?>) triggers.getField("EQUIP").get(null)).get();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Modular Golems has no equip trigger", e);
        }
    }

    /* Equipment */

    /**
     * {@code item.getGolemModifiers(stack, entity, slot)}: Modular Golems 3 hands the modifiers to a consumer, keyed by attribute
     * holder; the 1.20.1 map is keyed by attribute.
     */
    public static Multimap<Attribute, AttributeModifier> getGolemModifiers(Object item, ItemStack stack, Entity entity, EquipmentSlot slot) {
        Multimap<Attribute, AttributeModifier> out = LinkedHashMultimap.create();
        BiConsumer<Holder<Attribute>, AttributeModifier> consumer = (attribute, modifier) -> out.put(attribute.value(), modifier);
        call(item, "forEachModifier", new Class<?>[] {ItemStack.class, Entity.class, EquipmentSlot.class, BiConsumer.class}, stack, entity, slot, consumer);
        return out;
    }

    /**
     * {@code forEachModifier(stack, entity, slot, consumer)} of Modular Golems 3 for golem equipment of 1.20.1 addons, which
     * answer Modular Golems 2's {@code getGolemModifiers(stack, entity, slot)} instead (Extended Tinker's golem armor works
     * out its Tinkers' stats there). Dog armor of Modular Golems 2 sat in the chest slot; dog golems wear it on the body now,
     * so the body asks for the chest's modifiers.
     */
    @SuppressWarnings("unchecked")
    public static void forEachModifier(Object item, ItemStack stack, Entity entity, EquipmentSlot slot, BiConsumer<Holder<Attribute>, AttributeModifier> consumer) {
        EquipmentSlot asked = slot == EquipmentSlot.BODY && LegacyGolems.isLegacyDogArmor((Item) item) ? EquipmentSlot.CHEST : slot;
        Multimap<Attribute, AttributeModifier> modifiers = (Multimap<Attribute, AttributeModifier>) call(item, "getGolemModifiers",
                new Class<?>[] {ItemStack.class, Entity.class, EquipmentSlot.class}, stack, entity, asked);
        if (modifiers != null) {
            modifiers.forEach((attribute, modifier) -> consumer.accept(neotinkers.legacy.mc.LegacyAttributes.holder(attribute), modifier));
        }
    }

    /** The arguments of a Modular Golems 2 equipment constructor, on their way to the Modular Golems 3 one */
    public record EquipArgs(EquipmentSlot slot, Supplier<?> type, java.util.function.Consumer<ItemAttributeModifiers.Builder> attributes) {
    }

    /**
     * Converter: the arguments of {@code GolemEquipmentItem(properties, slot, type, attributes)}. Modular Golems 2 filled a
     * Guava multimap builder keyed by attribute, Modular Golems 3 fills the item's attribute modifiers: the addon's consumer
     * fills a multimap builder whose entries become modifiers of the item's slot.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static EquipArgs equipArgs(EquipmentSlot slot, Supplier<?> type, java.util.function.Consumer<?> legacy) {
        java.util.function.Consumer<ItemAttributeModifiers.Builder> attributes = builder -> {
            com.google.common.collect.ImmutableMultimap.Builder<Object, Object> map = com.google.common.collect.ImmutableMultimap.builder();
            ((java.util.function.Consumer) legacy).accept(map);
            net.minecraft.world.entity.EquipmentSlotGroup group = net.minecraft.world.entity.EquipmentSlotGroup.bySlot(slot);
            map.build().forEach((attribute, modifier) -> {
                Holder<Attribute> holder = attribute instanceof Holder<?> h ? (Holder<Attribute>) h
                        : neotinkers.legacy.mc.LegacyAttributes.holder((Attribute) attribute);
                builder.add(holder, (AttributeModifier) modifier, group);
            });
        };
        return new EquipArgs(slot, type, attributes);
    }

    public static EquipmentSlot equipSlot(EquipArgs args) {
        return args.slot();
    }

    public static Supplier<?> equipType(EquipArgs args) {
        return args.type();
    }

    public static java.util.function.Consumer<?> equipAttributes(EquipArgs args) {
        return args.attributes();
    }

    /** {@code GolemEquipmentItem.UUID}: the per slot modifier ids of Modular Golems 2, for every slot of 1.21.1 */
    public static synchronized EnumMap<EquipmentSlot, UUID> equipmentUuids() {
        if (equipmentUuids == null) {
            EnumMap<EquipmentSlot, UUID> map = new EnumMap<>(EquipmentSlot.class);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                map.put(slot, uuidFromString("modulargolems:metalgolem_" + slot.getName()));
            }
            equipmentUuids = map;
        }
        return equipmentUuids;
    }

    /** L2's name based UUID (L2 Core keeps the 1.20.1 function), a name UUID without L2 */
    private static UUID uuidFromString(String name) {
        try {
            Class<?> math = Class.forName("dev.xkmc.l2core.util.MathHelper", true, ModularGolemsCompat.class.getClassLoader());
            return (UUID) math.getMethod("getUUIDFromString", String.class).invoke(null, name);
        } catch (ReflectiveOperationException | LinkageError e) {
            return UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    /**
     * {@code dog.getItemBySlot(slot)} on a dog golem: Modular Golems 2 dog armor sat in the chest slot, Modular Golems 3 dog
     * golems wear it on the body (the slot their equipment menu fills).
     */
    public static ItemStack dogItemBySlot(net.minecraft.world.entity.LivingEntity dog, EquipmentSlot slot) {
        return dog.getItemBySlot(slot == EquipmentSlot.CHEST ? EquipmentSlot.BODY : slot);
    }
}
