package neotinkers.legacy.mc;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Minecraft 1.20.1's {@code ArmorMaterial} interface (and its {@code ArmorMaterials} enum). In 1.21.1 a material is a
 * registered record, which 1.20.1 code cannot implement; translated addons implement and use this interface instead.
 * Calls on a material go through {@link LegacyArmorMaterials}, which also answers for 1.21.1 materials and Tinkers'
 * armor materials (they no longer implement the vanilla type).
 */
public interface LegacyArmorMaterial {
    int getDurabilityForType(ArmorItem.Type type);

    int getDefenseForType(ArmorItem.Type type);

    int getEnchantmentValue();

    SoundEvent getEquipSound();

    Ingredient getRepairIngredient();

    String getName();

    float getToughness();

    float getKnockbackResistance();
}
