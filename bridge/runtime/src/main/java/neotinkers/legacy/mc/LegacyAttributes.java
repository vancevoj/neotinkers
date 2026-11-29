package neotinkers.legacy.mc;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.item.ArmorItem;

import java.util.EnumMap;
import java.util.Locale;
import java.util.UUID;

/**
 * Attributes are Holders in 1.21.1 and modifiers are identified by a ResourceLocation instead of a UUID. A legacy
 * UUID becomes the id {@code neotinkers_legacy:uuid/<uuid>} and is read back from it, so code comparing UUIDs keeps
 * working.
 */
public final class LegacyAttributes {
    private static final String NAMESPACE = "neotinkers_legacy";
    private static final String PREFIX = "uuid/";

    private LegacyAttributes() {
    }

    /** 1.20.1 {@code Item.BASE_ATTACK_DAMAGE_UUID} and {@code BASE_ATTACK_SPEED_UUID} */
    public static final UUID BASE_ATTACK_DAMAGE_UUID = UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF");
    public static final UUID BASE_ATTACK_SPEED_UUID = UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3");

    public static ResourceLocation id(UUID uuid) {
        if (BASE_ATTACK_DAMAGE_UUID.equals(uuid)) {
            return net.minecraft.world.item.Item.BASE_ATTACK_DAMAGE_ID;
        }
        if (BASE_ATTACK_SPEED_UUID.equals(uuid)) {
            return net.minecraft.world.item.Item.BASE_ATTACK_SPEED_ID;
        }
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, PREFIX + uuid.toString().toLowerCase(Locale.ROOT));
    }

    public static Holder<Attribute> holder(Attribute attribute) {
        return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute);
    }

    public static AttributeModifier modifier(UUID uuid, String name, double amount, AttributeModifier.Operation operation) {
        return new AttributeModifier(id(uuid), amount, operation);
    }

    /** The legacy name-only constructor gave every modifier a random UUID. */
    public static AttributeModifier modifier(String name, double amount, AttributeModifier.Operation operation) {
        return new AttributeModifier(id(UUID.randomUUID()), amount, operation);
    }

    public static UUID uuid(AttributeModifier modifier) {
        ResourceLocation id = modifier.id();
        if (id.getNamespace().equals(NAMESPACE) && id.getPath().startsWith(PREFIX)) {
            try {
                return UUID.fromString(id.getPath().substring(PREFIX.length()));
            } catch (IllegalArgumentException ignored) {
                // fall through to a stable name based UUID
            }
        }
        return UUID.nameUUIDFromBytes(id.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public static String name(AttributeModifier modifier) {
        return modifier.id().toString();
    }

    public static AttributeModifier getModifier(AttributeInstance instance, UUID uuid) {
        return instance.getModifier(id(uuid));
    }

    public static void removeModifier(AttributeInstance instance, UUID uuid) {
        instance.removeModifier(id(uuid));
    }

    public static boolean hasModifier(AttributeInstance instance, AttributeModifier modifier) {
        return instance.hasModifier(modifier.id());
    }

    public static void removeModifier(AttributeInstance instance, AttributeModifier modifier) {
        instance.removeModifier(modifier.id());
    }

    public static AttributeInstance getAttribute(LivingEntity entity, Attribute attribute) {
        return entity.getAttribute(holder(attribute));
    }

    public static double getAttributeValue(LivingEntity entity, Attribute attribute) {
        return entity.getAttributeValue(holder(attribute));
    }

    public static double getAttributeBaseValue(LivingEntity entity, Attribute attribute) {
        return entity.getAttributeBaseValue(holder(attribute));
    }

    public static AttributeInstance getInstance(AttributeMap map, Attribute attribute) {
        return map.getInstance(holder(attribute));
    }

    public static double getValue(AttributeMap map, Attribute attribute) {
        return map.getValue(holder(attribute));
    }

    /** The fixed per-slot armor modifier UUIDs of 1.20.1, for code that still builds its modifiers from them. */
    public static EnumMap<ArmorItem.Type, UUID> armorModifierUuidPerType() {
        EnumMap<ArmorItem.Type, UUID> map = new EnumMap<>(ArmorItem.Type.class);
        map.put(ArmorItem.Type.BOOTS, UUID.fromString("845DB27C-C624-495F-8C9F-6020A9A58B6B"));
        map.put(ArmorItem.Type.LEGGINGS, UUID.fromString("D8499B04-0E66-4726-AB29-64469D734E0D"));
        map.put(ArmorItem.Type.CHESTPLATE, UUID.fromString("9F3D476D-C118-4544-8365-64846904B48E"));
        map.put(ArmorItem.Type.HELMET, UUID.fromString("2AD3F246-FEE1-4E67-B886-69FD380BB150"));
        map.put(ArmorItem.Type.BODY, UUID.fromString("C1C72771-8B8E-BA4A-ACE0-81A93C8928B2"));
        return map;
    }

    public static AttributeSupplier.Builder add(AttributeSupplier.Builder builder, Attribute attribute, double value) {
        return builder.add(holder(attribute), value);
    }

    public static AttributeSupplier.Builder add(AttributeSupplier.Builder builder, Attribute attribute) {
        return builder.add(holder(attribute));
    }

    /** Tinkers' 1.20.1 {@code TooltipUtil.addAttribute} took the modifier's UUID; Neo Tinkers' takes its id */
    public static void addAttributeTooltip(Attribute attribute, AttributeModifier.Operation operation, double amount, UUID uuid,
                                           net.minecraft.world.entity.player.Player player, java.util.List<net.minecraft.network.chat.Component> tooltip) {
        slimeknights.tconstruct.library.tools.helper.TooltipUtil.addAttribute(attribute, operation, amount, id(uuid), player, tooltip);
    }

    public static Attribute value(Holder<Attribute> holder) {
        return holder.value();
    }
}
