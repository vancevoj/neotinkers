package neotinkers.legacy.mc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Buffer calls that need registry access in 1.21.1. Legacy addon packets are written and read by the same addon code
 * on both sides, so these only have to agree with each other.
 */
public final class LegacyNetwork {
    private LegacyNetwork() {
    }

    public static FriendlyByteBuf writeComponent(FriendlyByteBuf buf, Component component) {
        buf.writeUtf(Component.Serializer.toJson(component, LegacyContext.registries()));
        return buf;
    }

    public static Component readComponent(FriendlyByteBuf buf) {
        Component c = Component.Serializer.fromJson(buf.readUtf(), LegacyContext.registries());
        return c == null ? Component.empty() : c;
    }

    public static FriendlyByteBuf writeItem(FriendlyByteBuf buf, ItemStack stack) {
        if (buf instanceof RegistryFriendlyByteBuf rb) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(rb, stack);
        } else {
            buf.writeNbt(stack.isEmpty() ? new CompoundTag() : LegacyItemStack.save(stack, new CompoundTag()));
        }
        return buf;
    }

    public static ItemStack readItem(FriendlyByteBuf buf) {
        if (buf instanceof RegistryFriendlyByteBuf rb) {
            return ItemStack.OPTIONAL_STREAM_CODEC.decode(rb);
        }
        CompoundTag tag = buf.readNbt();
        return tag == null || tag.isEmpty() ? ItemStack.EMPTY : LegacyItemStack.of(tag);
    }

    public static FriendlyByteBuf writeNbt(FriendlyByteBuf buf, CompoundTag tag) {
        return buf.writeNbt(tag);
    }

    /** Forge's {@code writeItemStack(stack, limitedTag)}: the full stack, as {@link #writeItem} writes it */
    public static FriendlyByteBuf writeItemStack(FriendlyByteBuf buf, ItemStack stack, boolean limitedTag) {
        return writeItem(buf, stack);
    }
}
