package neotinkers.legacy.mc;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import slimeknights.tconstruct.library.tools.item.armor.DummyArmorMaterial;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 1.20.1 armor material calls on any material a translated addon holds: its own {@link LegacyArmorMaterial}s, 1.21.1
 * materials (records, or holders of them) and Tinkers' armor materials. 1.20.1 Tinkers materials reported 0 for every
 * stat and their id as name (Tinkers computes armor from the tool), which the Tinkers branch keeps.
 */
public final class LegacyArmorMaterials {
    private LegacyArmorMaterials() {
    }

    /** Vanilla durability multipliers of 1.20.1 (1.21.1 keeps them on the items, not the material). */
    private static final Map<String, Integer> VANILLA_DURABILITY = Map.of("leather", 5, "chainmail", 15, "iron", 15, "gold", 7,
            "diamond", 33, "turtle", 25, "netherite", 37, "armadillo", 4);

    /** A 1.21.1 material seen through the 1.20.1 interface. */
    public record Vanilla(Holder<ArmorMaterial> holder) implements LegacyArmorMaterial {
        private ArmorMaterial value() {
            return holder.value();
        }

        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return type.getDurability(VANILLA_DURABILITY.getOrDefault(getName(), 15));
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return value().getDefense(type);
        }

        @Override
        public int getEnchantmentValue() {
            return value().enchantmentValue();
        }

        @Override
        public SoundEvent getEquipSound() {
            return value().equipSound().value();
        }

        @Override
        public Ingredient getRepairIngredient() {
            return value().repairIngredient().get();
        }

        @Override
        public String getName() {
            return holder.unwrapKey().map(k -> k.location().getPath()).orElse("");
        }

        @Override
        public float getToughness() {
            return value().toughness();
        }

        @Override
        public float getKnockbackResistance() {
            return value().knockbackResistance();
        }
    }

    /** {@code ArmorMaterials.IRON} and friends (an enum in 1.20.1) */
    public static LegacyArmorMaterial leather() { return new Vanilla(ArmorMaterials.LEATHER); }
    public static LegacyArmorMaterial chain() { return new Vanilla(ArmorMaterials.CHAIN); }
    public static LegacyArmorMaterial iron() { return new Vanilla(ArmorMaterials.IRON); }
    public static LegacyArmorMaterial gold() { return new Vanilla(ArmorMaterials.GOLD); }
    public static LegacyArmorMaterial diamond() { return new Vanilla(ArmorMaterials.DIAMOND); }
    public static LegacyArmorMaterial turtle() { return new Vanilla(ArmorMaterials.TURTLE); }
    public static LegacyArmorMaterial netherite() { return new Vanilla(ArmorMaterials.NETHERITE); }

    @SuppressWarnings("unchecked")
    private static LegacyArmorMaterial view(Object material) {
        if (material instanceof LegacyArmorMaterial legacy) {
            return legacy;
        }
        if (material instanceof Holder<?> holder) {
            return new Vanilla((Holder<ArmorMaterial>) holder);
        }
        if (material instanceof ArmorMaterial record) {
            return new Vanilla(BuiltInRegistries.ARMOR_MATERIAL.wrapAsHolder(record));
        }
        return null;
    }

    public static int getDurabilityForType(Object material, ArmorItem.Type type) {
        LegacyArmorMaterial v = view(material);
        return v == null ? 0 : v.getDurabilityForType(type);
    }

    public static int getDefenseForType(Object material, ArmorItem.Type type) {
        LegacyArmorMaterial v = view(material);
        return v == null ? 0 : v.getDefenseForType(type);
    }

    public static int getEnchantmentValue(Object material) {
        LegacyArmorMaterial v = view(material);
        return v == null ? 0 : v.getEnchantmentValue();
    }

    public static SoundEvent getEquipSound(Object material) {
        if (material instanceof DummyArmorMaterial dummy) {
            return dummy.getEquipSound();
        }
        LegacyArmorMaterial v = view(material);
        return v == null ? SoundEvents.ARMOR_EQUIP_GENERIC.value() : v.getEquipSound();
    }

    public static Ingredient getRepairIngredient(Object material) {
        LegacyArmorMaterial v = view(material);
        return v == null ? Ingredient.EMPTY : v.getRepairIngredient();
    }

    public static String getName(Object material) {
        if (material instanceof DummyArmorMaterial dummy) {
            return dummy.getName();
        }
        LegacyArmorMaterial v = view(material);
        return v == null ? "" : v.getName();
    }

    public static float getToughness(Object material) {
        LegacyArmorMaterial v = view(material);
        return v == null ? 0 : v.getToughness();
    }

    public static float getKnockbackResistance(Object material) {
        LegacyArmorMaterial v = view(material);
        return v == null ? 0 : v.getKnockbackResistance();
    }

    /** {@code ArmorItem.getMaterial()}: the material in its 1.20.1 shape. */
    public static Object getMaterial(ArmorItem item) {
        return new Vanilla(item.getMaterial());
    }

    /** A 1.21.1 material holder for a material a translated addon passes where 1.20.1 took the interface. */
    @SuppressWarnings("unchecked")
    public static Holder<ArmorMaterial> holder(Object material) {
        if (material instanceof DummyArmorMaterial dummy) {
            return dummy.getArmorMaterial();
        }
        if (material instanceof Vanilla vanilla) {
            return vanilla.holder();
        }
        if (material instanceof Holder<?> h) {
            return (Holder<ArmorMaterial>) h;
        }
        LegacyArmorMaterial legacy = (LegacyArmorMaterial) material;
        Map<ArmorItem.Type, Integer> defense = new EnumMap<>(ArmorItem.Type.class);
        for (ArmorItem.Type type : ArmorItem.Type.values()) {
            defense.put(type, type == ArmorItem.Type.BODY ? 0 : legacy.getDefenseForType(type));
        }
        ResourceLocation id = ResourceLocation.tryParse(legacy.getName().contains(":") ? legacy.getName() : "minecraft:" + legacy.getName());
        return Holder.direct(new ArmorMaterial(defense, legacy.getEnchantmentValue(), BuiltInRegistries.SOUND_EVENT.wrapAsHolder(legacy.getEquipSound()),
                legacy::getRepairIngredient, List.of(new ArmorMaterial.Layer(id == null ? ResourceLocation.withDefaultNamespace("iron") : id)),
                legacy.getToughness(), legacy.getKnockbackResistance()));
    }

    /** Tinkers' armor constructors take its dummy material in Neo Tinkers'. */
    public static DummyArmorMaterial dummy(Object material) {
        if (material instanceof DummyArmorMaterial dummy) {
            return dummy;
        }
        String name = getName(material);
        return new DummyArmorMaterial(ResourceLocation.tryParse(name.contains(":") ? name : "minecraft:" + name), getEquipSound(material));
    }

    /** {@code new ArmorItem(material, type, properties)} */
    public static ArmorItem armorItem(Object material, ArmorItem.Type type, Item.Properties properties) {
        return new ArmorItem(holder(material), type, properties);
    }

    /* Constructor adapters: the arguments of a 1.20.1 armor constructor while they are converted on the stack */

    public record ArmorArgs(Object material, ArmorItem.Type type, Item.Properties properties, Object extra) {
    }

    public static ArmorArgs args(Object material, ArmorItem.Type type, Item.Properties properties) {
        return new ArmorArgs(material, type, properties, null);
    }

    public static ArmorArgs args(Object material, ArmorItem.Type type, Item.Properties properties, Object extra) {
        return new ArmorArgs(material, type, properties, extra);
    }

    public static Holder<ArmorMaterial> argHolder(ArmorArgs args) {
        return holder(args.material());
    }

    public static DummyArmorMaterial argDummy(ArmorArgs args) {
        return dummy(args.material());
    }

    public static ArmorItem.Type argType(ArmorArgs args) {
        return args.type();
    }

    public static Item.Properties argProperties(ArmorArgs args) {
        return args.properties();
    }

    public static slimeknights.tconstruct.library.tools.definition.ToolDefinition argToolDefinition(ArmorArgs args) {
        return (slimeknights.tconstruct.library.tools.definition.ToolDefinition) args.extra();
    }

    /** {@code new ModifiableArmorItem(material, type, properties, definition)}: Neo Tinkers' takes its dummy material */
    public static slimeknights.tconstruct.library.tools.item.armor.ModifiableArmorItem modifiableArmorItem(Object material, ArmorItem.Type type,
            Item.Properties properties, slimeknights.tconstruct.library.tools.definition.ToolDefinition definition) {
        return new slimeknights.tconstruct.library.tools.item.armor.ModifiableArmorItem(dummy(material), type, properties, definition);
    }

}
