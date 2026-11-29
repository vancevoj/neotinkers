package neotinkers.legacy.mc;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * Minecraft 1.20.1's {@code HorseArmorItem}: a protection value and a texture. 1.21.1 horse armor is an animal armor
 * item worn in the body slot; this one keeps the 1.20.1 protection and texture (the material only satisfies the
 * constructor).
 */
public class HorseArmorItem extends AnimalArmorItem {
    private final int protection;
    private final ResourceLocation texture;

    public HorseArmorItem(int protection, String identifier, Item.Properties properties) {
        this(protection, ResourceLocation.withDefaultNamespace("textures/entity/horse/armor/horse_armor_" + identifier + ".png"), properties);
    }

    public HorseArmorItem(int protection, ResourceLocation texture, Item.Properties properties) {
        super(ArmorMaterials.IRON, BodyType.EQUESTRIAN, false, properties);
        this.protection = protection;
        this.texture = texture;
    }

    public int getProtection() {
        return protection;
    }

    @Override
    public ResourceLocation getTexture() {
        return texture;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        if (protection != 0) {
            builder.add(Attributes.ARMOR, new AttributeModifier(ResourceLocation.withDefaultNamespace("armor.body"), protection,
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.BODY);
        }
        return builder.build();
    }
}
