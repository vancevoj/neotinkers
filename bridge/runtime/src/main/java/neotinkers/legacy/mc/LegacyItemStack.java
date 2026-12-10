package neotinkers.legacy.mc;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.List;

import java.util.function.Consumer;
import javax.annotation.Nullable;

/**
 * ItemStack NBT of 1.20.1 over the 1.21.1 {@code minecraft:custom_data} component. Every call that hands out a tag
 * first gives the stack its own fresh copy of the data, so edits through the returned tag change this stack only
 * (components are shared between copies of a stack).
 */
public final class LegacyItemStack {
    private LegacyItemStack() {
    }

    /** A tag owned by this stack alone, live: changes to it are the stack's data. */
    private static CompoundTag own(ItemStack stack, CustomData current) {
        CustomData fresh = CustomData.of(current.copyTag());
        stack.set(DataComponents.CUSTOM_DATA, fresh);
        @SuppressWarnings("deprecation")
        CompoundTag live = fresh.getUnsafe();
        return live;
    }

    /**
     * A Tinkers tool's NBT: Neo Tinkers' keeps the whole 1.20.1 tool compound (tic_materials, tic_modifiers...) in its
     * tool data component, so for a tool the legacy item tag is that compound, as on Forge, owned by the stack like the
     * custom data above. Null when the stack has no tool data.
     */
    private static CompoundTag ownToolData(ItemStack stack) {
        var type = slimeknights.tconstruct.library.tools.nbt.ToolDataComponents.TOOL_DATA.get();
        CompoundTag current = stack.get(type);
        if (current == null) {
            return null;
        }
        CompoundTag fresh = current.copy();
        stack.set(type, fresh);
        return fresh;
    }

    public static CompoundTag getTag(ItemStack stack) {
        CompoundTag tool = ownToolData(stack);
        if (tool != null) {
            return LegacyItemTag.of(stack, tool);
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : LegacyItemTag.of(stack, own(stack, data));
    }

    public static CompoundTag getOrCreateTag(ItemStack stack) {
        CompoundTag tool = ownToolData(stack);
        if (tool != null) {
            return LegacyItemTag.of(stack, tool);
        }
        if (!stack.has(DataComponents.CUSTOM_DATA) && stack.getItem() instanceof slimeknights.tconstruct.library.tools.item.IModifiable) {
            // a tool with no data yet: its tag starts as its tool data, as Neo Tinkers' own tool stacks start it, so
            // everything a 1.20.1 addon writes to the tool stays in the one place Neo Tinkers' reads
            CompoundTag fresh = new CompoundTag();
            stack.set(slimeknights.tconstruct.library.tools.nbt.ToolDataComponents.TOOL_DATA.get(), fresh);
            return LegacyItemTag.of(stack, fresh);
        }
        return LegacyItemTag.of(stack, own(stack, stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)));
    }

    public static boolean hasTag(ItemStack stack) {
        CompoundTag tool = stack.get(slimeknights.tconstruct.library.tools.nbt.ToolDataComponents.TOOL_DATA.get());
        if (tool != null && !tool.isEmpty()) {
            return true;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && !data.isEmpty();
    }

    public static void setTag(ItemStack stack, CompoundTag tag) {
        var toolType = slimeknights.tconstruct.library.tools.nbt.ToolDataComponents.TOOL_DATA.get();
        if (stack.has(toolType) || (tag != null && !stack.has(DataComponents.CUSTOM_DATA)
                && stack.getItem() instanceof slimeknights.tconstruct.library.tools.item.IModifiable)) {
            // a tool's legacy tag is its tool data
            if (tag == null) {
                stack.remove(toolType);
            } else {
                CompoundTag copy = tag.copy();
                stack.set(toolType, copy);
                LegacyItemTag.applyAll(stack, copy);
            }
            return;
        }
        if (tag != null) {
            LegacyItemTag.applyAll(stack, tag);
        }
        if (tag == null) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    public static CompoundTag getTagElement(ItemStack stack, String key) {
        CompoundTag tag = getTag(stack);
        return tag != null && tag.contains(key, Tag.TAG_COMPOUND) ? tag.getCompound(key) : null;
    }

    public static CompoundTag getOrCreateTagElement(ItemStack stack, String key) {
        CompoundTag tag = getOrCreateTag(stack);
        if (!tag.contains(key, Tag.TAG_COMPOUND)) {
            tag.put(key, new CompoundTag());
        }
        return tag.getCompound(key);
    }

    public static void removeTagKey(ItemStack stack, String key) {
        CompoundTag tag = getTag(stack);
        if (tag != null) {
            tag.remove(key);
            if (tag.isEmpty()) {
                stack.remove(DataComponents.CUSTOM_DATA);
            }
        }
    }

    public static void addTagElement(ItemStack stack, String key, Tag value) {
        getOrCreateTag(stack).put(key, value);
    }

    /** Reads the 1.21.1 format, and the 1.20.1 one ({@code id}, {@code Count}, {@code tag}) that legacy code writes by hand. */
    public static ItemStack of(CompoundTag tag) {
        if (tag.contains("Count")) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("id"));
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id), Math.max(1, tag.getByte("Count")));
            if (tag.contains("tag", Tag.TAG_COMPOUND)) {
                setTag(stack, tag.getCompound("tag"));
            }
            return stack;
        }
        return ItemStack.parseOptional(LegacyContext.registries(), tag);
    }

    public static CompoundTag save(ItemStack stack, CompoundTag into) {
        if (stack.isEmpty()) {
            return into;
        }
        return (CompoundTag) stack.save(LegacyContext.registries(), into);
    }

    /** The legacy break callback got the entity; 1.21.1 hands over the item and only damages on the server. */
    public static <T extends LivingEntity> void hurtAndBreak(ItemStack stack, int amount, T entity, Consumer<T> onBroken) {
        if (entity.level() instanceof ServerLevel level) {
            if (!stack.isDamageableItem() && stack.getItem() instanceof slimeknights.tconstruct.library.tools.item.IModifiable) {
                // a Tinkers tool keeps its durability in its tool data; 1.21.1 only damages items with a vanilla max damage,
                // 1.20.1 reached Tinkers' damage through canBeDepleted and damageItem (Extended Tinker's dragon armor)
                if (amount > 0 && slimeknights.tconstruct.library.tools.helper.ToolDamageUtil.damage(
                        slimeknights.tconstruct.library.tools.nbt.ToolStack.from(stack), amount, entity, stack)) {
                    onBroken.accept(entity);
                }
                return;
            }
            stack.hurtAndBreak(amount, level, entity, item -> onBroken.accept(entity));
        }
    }

    /** Forge's {@code equals(stack, limitTags)}: with limitTags only item and count matter. */
    public static boolean equals(ItemStack self, ItemStack other, boolean limitTags) {
        if (self.isEmpty()) {
            return other.isEmpty();
        }
        return self.getCount() == other.getCount() && (limitTags ? ItemStack.isSameItem(self, other) : ItemStack.isSameItemSameComponents(self, other));
    }

    public static List<Component> getTooltipLines(ItemStack stack, Player player, TooltipFlag flag) {
        return stack.getTooltipLines(Item.TooltipContext.of(player == null ? null : player.level()), player, flag);
    }

    public static void hurtEnemy(ItemStack stack, LivingEntity target, Player attacker) {
        stack.hurtEnemy(target, attacker);
    }

    public static void setRepairCost(ItemStack stack, int cost) {
        stack.set(DataComponents.REPAIR_COST, cost);
    }

    public static int getBaseRepairCost(ItemStack stack) {
        return stack.getOrDefault(DataComponents.REPAIR_COST, 0);
    }

    public static CompoundTag getBlockEntityData(ItemStack stack) {
        CustomData data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        return data == null ? null : data.copyTag();
    }

    /**
     * 1.20.1 {@code hurt(amount, random, player)}: damages the stack (unbreaking applies) without breaking it and returns
     * whether it is broken now; the caller removes it.
     */
    public static boolean hurt(ItemStack stack, int amount, RandomSource random, @Nullable ServerPlayer player) {
        if (!stack.isDamageableItem()) {
            return false;
        }
        if (amount > 0) {
            ServerLevel level = player != null ? player.serverLevel() : overworld();
            if (level != null) {
                amount = EnchantmentHelper.processDurabilityChange(level, stack, amount);
            }
            if (amount <= 0) {
                return false;
            }
        }
        int damage = stack.getDamageValue() + amount;
        if (player != null && amount != 0) {
            CriteriaTriggers.ITEM_DURABILITY_CHANGED.trigger(player, stack, damage);
        }
        stack.setDamageValue(damage);
        return damage >= stack.getMaxDamage();
    }

    @Nullable
    private static ServerLevel overworld() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null ? server.overworld() : null;
    }

    /** 1.20.1 had no entity argument; items that need one see none */
    public static int getUseDuration(ItemStack stack) {
        try {
            return stack.getUseDuration(null);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    public static boolean hasCustomHoverName(ItemStack stack) {
        return stack.has(DataComponents.CUSTOM_NAME);
    }

    public static boolean isEdible(ItemStack stack) {
        return stack.has(DataComponents.FOOD);
    }

    /** 1.20.1 per slot modifiers, the item's defaults included */
    public static Multimap<Attribute, AttributeModifier> getAttributeModifiers(ItemStack stack, EquipmentSlot slot) {
        Multimap<Attribute, AttributeModifier> out = LinkedHashMultimap.create();
        for (ItemAttributeModifiers.Entry e : stack.getAttributeModifiers().modifiers()) {
            if (e.slot().test(slot)) {
                out.put(e.attribute().value(), e.modifier());
            }
        }
        return out;
    }

    public static ItemStack setHoverName(ItemStack stack, Component name) {
        stack.set(DataComponents.CUSTOM_NAME, name);
        return stack;
    }

    /** Forge's ItemStack.serializeNBT */
    public static CompoundTag serializeNBT(ItemStack stack) {
        Tag tag = stack.saveOptional(LegacyContext.registries());
        return tag instanceof CompoundTag c ? c : new CompoundTag();
    }

    public static boolean isEdible(Item item) {
        return item.components().has(DataComponents.FOOD);
    }

    public static boolean isFireResistant(Item item) {
        return item.components().has(DataComponents.FIRE_RESISTANT);
    }

    public static boolean isCorrectToolForDrops(Item item, BlockState state) {
        return item.isCorrectToolForDrops(item.getDefaultInstance(), state);
    }

    public static Fluid getFluid(BucketItem bucket) {
        return bucket.content;
    }

    public static int getChargeDuration(ItemStack crossbow) {
        try {
            return CrossbowItem.getChargeDuration(crossbow, null);
        } catch (RuntimeException e) {
            return 25;
        }
    }

    /** 1.21.1 keeps the loaded projectiles on the stack; uncharging clears them */
    public static void setCharged(ItemStack crossbow, boolean charged) {
        if (!charged) {
            crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
        }
    }

    /** 1.20.1 per slot default modifiers of an item (its attribute modifier component), for super calls */
    public static Multimap<Attribute, AttributeModifier> defaultModifiers(Item item, EquipmentSlot slot) {
        Multimap<Attribute, AttributeModifier> out = LinkedHashMultimap.create();
        ItemAttributeModifiers mods = item.components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        for (ItemAttributeModifiers.Entry e : mods.modifiers()) {
            if (e.slot().test(slot)) {
                out.put(e.attribute().value(), e.modifier());
            }
        }
        return out;
    }

    /** 1.21.1 per stack default modifiers of an item that still answers per slot (its 1.20.1 override) */
    @SuppressWarnings("unchecked")
    public static ItemAttributeModifiers defaultModifiers(Item item, ItemStack stack) {
        try {
            java.lang.reflect.Method old = item.getClass().getMethod("getDefaultAttributeModifiers", EquipmentSlot.class);
            ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                Multimap<Attribute, AttributeModifier> mods = (Multimap<Attribute, AttributeModifier>) old.invoke(item, slot);
                if (mods != null) {
                    mods.forEach((attribute, modifier) -> builder.add(LegacyAttributes.holder(attribute), modifier,
                            net.minecraft.world.entity.EquipmentSlotGroup.bySlot(slot)));
                }
            }
            return builder.build();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return item.components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        }
    }

    /** Forge's {@code ItemHandlerHelper.copyStackWithSize} */
    public static ItemStack copyStackWithSize(ItemStack stack, int size) {
        if (size == 0) {
            return ItemStack.EMPTY;
        }
        ItemStack copy = stack.copy();
        copy.setCount(size);
        return copy;
    }

    /** Forge's {@code Item.shouldOverrideMultiplayerNbt()} default: the stack's data goes to clients */
    public static boolean shouldOverrideMultiplayerNbt(net.minecraft.world.item.Item item) {
        return true;
    }

    /** Forge's {@code ItemStack.getShareTag()}: the stack's data as sent to clients, its component changes in 1.21.1 */
    public static CompoundTag getShareTag(ItemStack stack) {
        net.minecraft.core.component.DataComponentPatch patch = stack.getComponentsPatch();
        if (patch.isEmpty()) {
            return null;
        }
        Tag tag = net.minecraft.core.component.DataComponentPatch.CODEC.encodeStart(
                LegacyContext.registries().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), patch).result().orElse(null);
        return tag instanceof CompoundTag c ? c : null;
    }

    /** Forge's {@code ItemStack.readShareTag(tag)}: applies data written by {@link #getShareTag} */
    public static void readShareTag(ItemStack stack, CompoundTag tag) {
        if (tag == null || tag.isEmpty()) {
            return;
        }
        net.minecraft.core.component.DataComponentPatch.CODEC.parse(
                LegacyContext.registries().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), tag).result().ifPresent(stack::applyComponents);
    }
}
