package neotinkers.legacy.tinkers;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import slimeknights.tconstruct.library.tools.nbt.ToolDataComponents;
import slimeknights.tconstruct.library.utils.RestrictedCompoundTag;

import javax.annotation.Nullable;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Raw tool data of 1.20.1 Tinkers addons stored under a data component id.
 * <p>
 * On Forge 1.20.1 a modifier's raw data hook wrote straight into the tool's item NBT, where other mods read it: Tinkers'
 * Spellbooks keeps each tool's Iron's Spells spell container under {@code irons_spellbooks:spell_container}, the key Iron's
 * Spells reads on 1.20.1. In Neo Tinkers' 1.21.1 raw data stays inside the {@code tconstruct:tool_data} component, and
 * Iron's Spells keeps its container in the data component of that id. Raw keys named after a data component are kept in
 * step with that component: written tool data sets the component, a tool read from a stack gets the component's value back
 * (so a spell inscribed through Iron's Spells is what the addon reads on the next rebuild).
 */
public final class LegacyToolComponents {
    /** Components raw tool data has written this session */
    private static final Set<DataComponentType<?>> MIRRORED = ConcurrentHashMap.newKeySet();

    private LegacyToolComponents() {
    }

    /** After tool data is written to a stack: raw keys named after a data component set that component. */
    public static void push(ItemStack stack, CompoundTag tag) {
        for (String key : tag.getAllKeys()) {
            DataComponentType<?> type = type(key);
            if (type != null) {
                set(stack, type, tag.get(key));
            }
        }
    }

    /** When a tool is read from a stack: components the raw data mirrors go back into the raw data. */
    public static void pull(ItemStack stack, RestrictedCompoundTag raw) {
        Set<DataComponentType<?>> types = new LinkedHashSet<>(MIRRORED);
        CompoundTag stored = stack.get(ToolDataComponents.TOOL_DATA.get());
        if (stored != null) {
            for (String key : stored.getAllKeys()) {
                DataComponentType<?> type = type(key);
                if (type != null) {
                    types.add(type);
                }
            }
        }
        for (DataComponentType<?> type : types) {
            get(stack, type, raw);
        }
    }

    private static <T> void set(ItemStack stack, DataComponentType<T> type, @Nullable Tag value) {
        Codec<T> codec = type.codec();
        if (codec != null && value != null) {
            codec.parse(NbtOps.INSTANCE, value).result().ifPresent(parsed -> {
                stack.set(type, parsed);
                MIRRORED.add(type);
            });
        }
    }

    private static <T> void get(ItemStack stack, DataComponentType<T> type, RestrictedCompoundTag raw) {
        T value = stack.get(type);
        ResourceLocation id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
        Codec<T> codec = type.codec();
        if (value != null && id != null && codec != null) {
            codec.encodeStart(NbtOps.INSTANCE, value).result().ifPresent(tag -> raw.put(id.toString(), tag));
        }
    }

    /** The data component a raw key names, if any; Tinkers' own tool data is never mirrored */
    @Nullable
    private static DataComponentType<?> type(String key) {
        if (key.indexOf(':') < 0) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(key);
        if (id == null) {
            return null;
        }
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(id);
        return type == ToolDataComponents.TOOL_DATA.get() ? null : type;
    }
}
