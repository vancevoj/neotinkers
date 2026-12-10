package neotinkers.legacy.compat.iceandfire;

import com.iafenvoy.iceandfire.data.DragonArmorMaterial;
import com.iafenvoy.iceandfire.data.DragonArmorPart;
import com.iafenvoy.iceandfire.item.DragonArmorItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import slimeknights.tconstruct.library.materials.definition.MaterialId;
import slimeknights.tconstruct.library.tools.item.IModifiable;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ice and Fire's dragon armor item ({@code ItemDragonArmor}) as Community Edition's {@link DragonArmorItem}, for addons
 * that extend it (Extended Tinker's Tinkers dragon armor).
 * <ul>
 *   <li>the old item took its slot as a number, 0 head, 1 neck, 2 body, 3 tail, which is the order of Community Edition's
 *       {@link DragonArmorPart};</li>
 *   <li>the old armor type field could be changed, Community Edition's is final: an addon setting it changes nothing
 *       (Extended Tinker set it for every new stack to the tool's material, so all its armor showed the material of the
 *       last stack made); dragons draw Tinkers dragon armor by its own material instead
 *       ({@code DragonArmorTextureMixin}).</li>
 * </ul>
 */
public final class DragonArmor {
    /** Per addon armor class: its static map from Tinkers material to armor type, or a marker when it has none */
    private static final Map<Class<?>, Object> TYPES_BY_MATERIAL = new ConcurrentHashMap<>();
    private static final Object NONE = new Object();

    private DragonArmor() {
    }

    /**
     * Community Edition's texture for Tinkers dragon armor of an addon, by its head material: the armor class keeps a static
     * {@code Map<MaterialId, armor type>} named MATERIAL_TO_DRAGON_ARMOR_TYPE (Extended Tinker). Null for anything else.
     */
    @Nullable
    public static ResourceLocation texture(ItemStack stack, EquipmentSlot slot) {
        Item item = stack.getItem();
        if (!(item instanceof DragonArmorItem) || !(item instanceof IModifiable)) {
            return null;
        }
        Object types = TYPES_BY_MATERIAL.computeIfAbsent(item.getClass(), DragonArmor::typesOf);
        if (!(types instanceof Map<?, ?> map)) {
            return null;
        }
        DragonArmorPart part = DragonArmorPart.fromSlot(slot);
        if (part == null) {
            return null;
        }
        MaterialId material = ToolStack.from(stack).getMaterial(0).getId();
        if (!(map.get(material) instanceof DragonArmorMaterial type)) {
            return null;
        }
        return ResourceLocation.fromNamespaceAndPath("iceandfire",
                String.format(Locale.ROOT, "textures/entity/dragon_armor/armor_%s_%s.png", part.getId(), type.name()));
    }

    private static Object typesOf(Class<?> armorClass) {
        for (Class<?> c = armorClass; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField("MATERIAL_TO_DRAGON_ARMOR_TYPE");
                if (Modifier.isStatic(f.getModifiers()) && Map.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    Object map = f.get(null);
                    return map != null ? map : NONE;
                }
            } catch (NoSuchFieldException e) {
                // look further up
            } catch (ReflectiveOperationException | RuntimeException e) {
                return NONE;
            }
        }
        return NONE;
    }

    /** {@code new ItemDragonArmor(type, slot)}: the slot number as Community Edition's part */
    public static DragonArmorPart part(int slot) {
        DragonArmorPart[] parts = DragonArmorPart.values();
        return parts[Math.max(0, Math.min(slot, parts.length - 1))];
    }

    /** {@code armor.type} */
    public static DragonArmorMaterial type(DragonArmorItem armor) {
        return armor.type;
    }

    /** {@code armor.type = type}: final in Community Edition, see the class comment */
    public static void setType(DragonArmorItem armor, DragonArmorMaterial type) {
    }

    /** {@code armor.dragonSlot}: the part as the old slot number */
    public static int dragonSlot(DragonArmorItem armor) {
        return armor.dragonSlot.ordinal();
    }

    /** {@code armor.dragonSlot = slot}: final in Community Edition */
    public static void setDragonSlot(DragonArmorItem armor, int slot) {
    }
}
