package neotinkers.legacy.mc;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.extensions.IItemExtension;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Forge 1.20.1 item hooks NeoForge 21.1 reshaped or removed. For each: calls on an item ({@code item.hook(...)}) reach the
 * item's 1.21.1 hook, and super calls from a legacy override run Forge's default (read from Forge 47's IForgeItem), or
 * NeoForge's default where Forge's maps onto a NeoForge hook, without calling back into the override.
 */
public final class LegacyItemHooks {
    private LegacyItemHooks() {
    }

    // --- inventory and armor ticks: Forge's Inventory.tick called onInventoryTick(global slot, selected) for every
    // non empty slot; its default called onArmorTick for armor, then inventoryTick with the compartment's index ---

    public static void inventoryTick(Inventory inventory, ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        Item item = stack.getItem();
        if (entity instanceof Player player && (item instanceof LegacyInventoryTick || item instanceof LegacyArmorTick)) {
            int global;
            if (slot < inventory.items.size() && inventory.items.get(slot) == stack) {
                global = slot;
            } else if (slot < inventory.armor.size() && inventory.armor.get(slot) == stack) {
                global = inventory.items.size() + slot;
            } else {
                global = inventory.items.size() + inventory.armor.size() + slot;
            }
            if (item instanceof LegacyInventoryTick legacy) {
                legacy.neotinkers$onInventoryTick(stack, level, player, global, inventory.selected);
            } else {
                onInventoryTickDefault((IItemExtension) item, stack, level, player, global, inventory.selected);
            }
            return;
        }
        stack.inventoryTick(level, entity, slot, selected);
    }

    /** Forge 47 IForgeItem.onInventoryTick */
    public static void onInventoryTickDefault(IItemExtension self, ItemStack stack, Level level, Player player, int slotIndex, int selectedIndex) {
        Inventory inventory = player.getInventory();
        int vanillaIndex = slotIndex;
        if (slotIndex >= inventory.items.size()) {
            vanillaIndex -= inventory.items.size();
            if (vanillaIndex >= inventory.armor.size()) {
                vanillaIndex -= inventory.armor.size();
            } else if (self instanceof LegacyArmorTick armor) {
                armor.neotinkers$onArmorTick(stack, level, player);
            }
        }
        stack.inventoryTick(level, player, vanillaIndex, selectedIndex == vanillaIndex);
    }

    /** Forge 47 IForgeItem.onArmorTick: nothing */
    public static void onArmorTickDefault(IItemExtension self, ItemStack stack, Level level, Player player) {
    }

    public static void onInventoryTick(Item item, ItemStack stack, Level level, Player player, int slotIndex, int selectedIndex) {
        if (item instanceof LegacyInventoryTick legacy) {
            legacy.neotinkers$onInventoryTick(stack, level, player, slotIndex, selectedIndex);
        } else {
            onInventoryTickDefault(item, stack, level, player, slotIndex, selectedIndex);
        }
    }

    /** 1.21.1 items keep armor logic in inventoryTick (which NeoForge calls itself); only legacy items have onArmorTick */
    public static void onArmorTick(Item item, ItemStack stack, Level level, Player player) {
        if (item instanceof LegacyArmorTick legacy) {
            legacy.neotinkers$onArmorTick(stack, level, player);
        }
    }

    // --- canEquip: the entity is a LivingEntity in NeoForge ---

    public static boolean canEquip(Item item, ItemStack stack, EquipmentSlot slot, Entity entity) {
        return entity instanceof LivingEntity living ? item.canEquip(stack, slot, living) : slotForItem(stack) == slot;
    }

    /** Forge 47: {@code Mob.getEquipmentSlotForItem(stack) == slot} */
    public static boolean canEquipDefault(Item self, ItemStack stack, EquipmentSlot slot, Entity entity) {
        return slotForItem(stack) == slot;
    }

    /** 1.20.1 Mob.getEquipmentSlotForItem: Forge's item slot, then Equipable, else the main hand */
    private static EquipmentSlot slotForItem(ItemStack stack) {
        EquipmentSlot slot = stack.getEquipmentSlot();
        if (slot != null) {
            return slot;
        }
        Equipable equipable = Equipable.get(stack);
        return equipable != null ? equipable.getEquipmentSlot() : EquipmentSlot.MAINHAND;
    }

    // --- enchantments: holders in NeoForge ---

    public static int getEnchantmentLevel(Item item, ItemStack stack, Enchantment enchantment) {
        return item.getEnchantmentLevel(stack, LegacyEnchantments.holder(enchantment));
    }

    /** Forge 47: the stack's own enchantment level (NeoForge's default is the same) */
    public static int getEnchantmentLevelDefault(Item self, ItemStack stack, Enchantment enchantment) {
        return EnchantmentHelper.getTagEnchantmentLevel(LegacyEnchantments.holder(enchantment), stack);
    }

    public static Map<Enchantment, Integer> getAllEnchantments(Item item, ItemStack stack) {
        return toEnchantmentMap(item.getAllEnchantments(stack, enchantmentLookup()));
    }

    /** Forge 47: the stack's own enchantments (NeoForge's default is the same) */
    public static Map<Enchantment, Integer> getAllEnchantmentsDefault(Item self, ItemStack stack) {
        return toEnchantmentMap(stack.getTagEnchantments());
    }

    public static HolderLookup.RegistryLookup<Enchantment> enchantmentLookup() {
        return LegacyContext.registries().lookupOrThrow(Registries.ENCHANTMENT);
    }

    public static Map<Enchantment, Integer> toEnchantmentMap(ItemEnchantments enchantments) {
        Map<Enchantment, Integer> out = new LinkedHashMap<>();
        for (var e : enchantments.entrySet()) {
            out.put(e.getKey().value(), e.getIntValue());
        }
        return out;
    }

    /**
     * A 1.20.1 enchantment map as 1.21.1 item enchantments. Addons often fill the map from a Neo Tinkers' helper, which on
     * 1.21.1 keys it by enchantment holder (Extended Tinker's dragon armor): both kinds of key are read.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ItemEnchantments toItemEnchantments(Map<Enchantment, Integer> map) {
        ItemEnchantments.Mutable out = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        if (map != null) {
            for (Map.Entry entry : (java.util.Set<Map.Entry>) (java.util.Set) map.entrySet()) {
                Object key = entry.getKey();
                Holder<Enchantment> holder = key instanceof Holder<?> h ? (Holder<Enchantment>) h
                        : key instanceof Enchantment e ? LegacyEnchantments.holder(e) : null;
                if (holder != null && entry.getValue() instanceof Number level) {
                    out.set(holder, level.intValue());
                }
            }
        }
        return out.toImmutable();
    }

    /** The enchanting table: 1.20.1 canApplyAtEnchantingTable is NeoForge's isPrimaryItemFor */
    public static boolean canApplyAtEnchantingTable(Item item, ItemStack stack, Enchantment enchantment) {
        return item.isPrimaryItemFor(stack, LegacyEnchantments.holder(enchantment));
    }

    /** NeoForge 21.1's default isPrimaryItemFor (with its default supportsEnchantment), for the item's own super call */
    public static boolean canApplyAtEnchantingTableDefault(Item self, ItemStack stack, Enchantment enchantment) {
        if (stack.getItem() == Items.BOOK) {
            return true;
        }
        Holder<Enchantment> holder = LegacyEnchantments.holder(enchantment);
        Optional<HolderSet<Item>> primary = holder.value().definition().primaryItems();
        boolean supports = stack.is(Items.ENCHANTED_BOOK) || holder.value().isSupportedItem(stack);
        return supports && (primary.isEmpty() || stack.is(primary.get()));
    }

    // --- attribute modifiers: Forge's per slot and per stack modifiers are NeoForge's per stack component ---

    public static Multimap<Attribute, AttributeModifier> getAttributeModifiers(Item item, EquipmentSlot slot, ItemStack stack) {
        return forSlot(item.getDefaultAttributeModifiers(stack), slot);
    }

    /** Forge 47: the item's per slot defaults (the legacy item's own getDefaultAttributeModifiers(slot) when it has one) */
    @SuppressWarnings("unchecked")
    public static Multimap<Attribute, AttributeModifier> getAttributeModifiersDefault(Item self, EquipmentSlot slot, ItemStack stack) {
        try {
            java.lang.reflect.Method old = self.getClass().getMethod("getDefaultAttributeModifiers", EquipmentSlot.class);
            return (Multimap<Attribute, AttributeModifier>) old.invoke(self, slot);
        } catch (ReflectiveOperationException e) {
            return LegacyItemStack.defaultModifiers(self, slot);
        }
    }

    /** NeoForge's per stack modifiers of a legacy item that answers Forge's getAttributeModifiers(slot, stack) */
    @SuppressWarnings("unchecked")
    public static ItemAttributeModifiers stackModifiers(Item self, ItemStack stack) {
        try {
            java.lang.reflect.Method old = self.getClass().getMethod("getAttributeModifiers", EquipmentSlot.class, ItemStack.class);
            ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                Multimap<Attribute, AttributeModifier> mods = (Multimap<Attribute, AttributeModifier>) old.invoke(self, slot, stack);
                if (mods != null) {
                    mods.forEach((attribute, modifier) -> builder.add(LegacyAttributes.holder(attribute), modifier, EquipmentSlotGroup.bySlot(slot)));
                }
            }
            return builder.build();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return self.components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        }
    }

    private static Multimap<Attribute, AttributeModifier> forSlot(ItemAttributeModifiers modifiers, EquipmentSlot slot) {
        Multimap<Attribute, AttributeModifier> out = LinkedHashMultimap.create();
        for (ItemAttributeModifiers.Entry e : modifiers.modifiers()) {
            if (e.slot().test(slot)) {
                out.put(e.attribute().value(), e.modifier());
            }
        }
        return out;
    }

    // --- armor textures: a layer instead of Forge's "overlay" type, a ResourceLocation instead of a string ---

    private static java.lang.reflect.Field layerSuffix;

    /** Forge's type for a 1.21.1 armor layer: null for the base layer, "overlay" for the "_overlay" layer */
    public static String layerType(ArmorMaterial.Layer layer) {
        try {
            if (layerSuffix == null) {
                java.lang.reflect.Field f = ArmorMaterial.Layer.class.getDeclaredField("suffix");
                f.setAccessible(true);
                layerSuffix = f;
            }
            String suffix = (String) layerSuffix.get(layer);
            return suffix == null || suffix.isEmpty() ? null : suffix.startsWith("_") ? suffix.substring(1) : suffix;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    public static ResourceLocation armorTexture(String texture) {
        return texture == null ? null : ResourceLocation.tryParse(texture);
    }

    public static String getArmorTexture(Item item, ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        if (!(item instanceof ArmorItem armor)) {
            return null;
        }
        List<ArmorMaterial.Layer> layers = armor.getMaterial().value().layers();
        if (layers.isEmpty()) {
            return null;
        }
        ArmorMaterial.Layer layer = layers.get(0);
        for (ArmorMaterial.Layer l : layers) {
            if (java.util.Objects.equals(layerType(l), type)) {
                layer = l;
                break;
            }
        }
        ResourceLocation texture = item.getArmorTexture(stack, entity, slot, layer, slot == EquipmentSlot.LEGS);
        return texture == null ? null : texture.toString();
    }

    /** Forge 47: no texture of its own (null) */
    public static String getArmorTextureDefault(Item self, ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return null;
    }

    // --- rarity: a component in 1.21.1 (no item hook); Forge 47's Item.getRarity read from the item's component ---

    public static Rarity getRarity(Item item, ItemStack stack) {
        Rarity rarity = item.components().getOrDefault(DataComponents.RARITY, Rarity.COMMON);
        if (!stack.isEnchanted()) {
            return rarity;
        }
        return switch (rarity) {
            case COMMON, UNCOMMON -> Rarity.RARE;
            case RARE -> Rarity.EPIC;
            default -> rarity;
        };
    }

    // --- hooks NeoForge removed without a replacement: calls keep Forge's behaviour for items that still have them ---

    public static boolean onBlockStartBreak(Item item, ItemStack stack, BlockPos pos, Player player) {
        if (item instanceof slimeknights.tconstruct.library.tools.item.ModifiableItem tool) {
            return neotinkers.legacy.tinkers.LegacyTinkers.onBlockStartBreak(tool, stack, pos, player);
        }
        try {
            java.lang.reflect.Method m = item.getClass().getMethod("onBlockStartBreak", ItemStack.class, BlockPos.class, Player.class);
            return (Boolean) m.invoke(item, stack, pos, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** Forge 47: false */
    public static boolean onBlockStartBreakDefault(Item self, ItemStack stack, BlockPos pos, Player player) {
        return false;
    }

    /** verifyTagAfterLoad(tag) became verifyComponentsAfterLoad(stack); without the stack there is nothing to pass on */
    public static void verifyTagAfterLoad(Item item, CompoundTag tag) {
    }
}
