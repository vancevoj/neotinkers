package neotinkers.legacy.mc;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

import java.util.List;

import java.util.function.Consumer;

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

    public static CompoundTag getTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : own(stack, data);
    }

    public static CompoundTag getOrCreateTag(ItemStack stack) {
        return own(stack, stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY));
    }

    public static boolean hasTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && !data.isEmpty();
    }

    public static void setTag(ItemStack stack, CompoundTag tag) {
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
}
