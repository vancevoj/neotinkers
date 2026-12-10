package neotinkers.legacy.compat.l2;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import neotinkers.legacy.mc.LegacyArmorMaterials;

/**
 * Modular Golems 2 (1.20.1) {@code DogGolemArmorItem}. Modular Golems 3 dresses dog golems in the body slot, so this is a
 * canine animal armor item for that slot; the runtime equips it on right click, wears it down and draws it with the addon's
 * own renderer ({@link DogGolemArmorSpecialRenderer}).
 */
public class DogGolemArmorItem extends AnimalArmorItem implements neotinkers.legacy.mc.LegacyDyeableLeatherItem {
    /** Modular Golems 2's per slot modifier ids, which subclasses read */
    protected static final java.util.EnumMap<EquipmentSlot, java.util.UUID> UUID = ModularGolemsCompat.equipmentUuids();

    private final net.minecraft.core.Holder<net.minecraft.world.item.ArmorMaterial> legacyMaterial;
    private final com.google.common.base.Supplier<net.minecraft.world.item.component.ItemAttributeModifiers> legacyModifiers;

    /**
     * Wolf armor needs a registered material (its texture is named after the registry key); the addon's own material is
     * often unregistered (Tinkers' dummy material), so the item stands on armadillo wolf armor and takes its stats from the
     * addon's material.
     */
    public DogGolemArmorItem(Item.Properties properties, Object material, int defense, float toughness) {
        super(net.minecraft.world.item.ArmorMaterials.ARMADILLO, BodyType.CANINE, false, properties);
        this.legacyMaterial = LegacyArmorMaterials.holder(material);
        this.legacyModifiers = com.google.common.base.Suppliers.memoize(() -> {
            net.minecraft.world.item.component.ItemAttributeModifiers.Builder builder = net.minecraft.world.item.component.ItemAttributeModifiers.builder();
            net.minecraft.world.entity.EquipmentSlotGroup group = net.minecraft.world.entity.EquipmentSlotGroup.BODY;
            net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.withDefaultNamespace("armor.body");
            net.minecraft.world.item.ArmorMaterial value = legacyMaterial.value();
            int armor = value.getDefense(Type.BODY);
            if (armor != 0) {
                builder.add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, new net.minecraft.world.entity.ai.attributes.AttributeModifier(id, armor,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE), group);
            }
            if (value.toughness() != 0) {
                builder.add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS, new net.minecraft.world.entity.ai.attributes.AttributeModifier(id,
                        value.toughness(), net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE), group);
            }
            return builder.build();
        });
    }

    @Override
    public net.minecraft.world.item.component.ItemAttributeModifiers getDefaultAttributeModifiers() {
        return legacyModifiers.get();
    }

    @Override
    public int getDefense() {
        return legacyMaterial.value().getDefense(Type.BODY);
    }

    @Override
    public float getToughness() {
        return legacyMaterial.value().toughness();
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return legacyMaterial.value().repairIngredient().get().test(repair);
    }

    /** The slot Modular Golems 2 put dog armor in, the body slot now */
    public EquipmentSlot getSlot() {
        return EquipmentSlot.BODY;
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.BODY;
    }

    public EquipmentSlot getEquipmentSlot(ItemStack stack) {
        return EquipmentSlot.BODY;
    }

    public boolean isFor(EntityType<?> type) {
        return "modulargolems:dog_golem".equals(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }
}
