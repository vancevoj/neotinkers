package neotinkers.legacy.mc;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.Unbreakable;

import java.util.Map;

/**
 * The 1.20.1 item tag a legacy addon gets for a stack: the stack's own compound (custom data, or a Tinkers tool's
 * tool data), shared with this view, so every write lands there. 1.20.1 item tag keys that 1.21.1 turned into
 * components also act on the component, as they acted on the item on Forge: {@code Unbreakable} and
 * {@code CustomModelData} (Tinker's Newlife makes its Durandal sword unbreakable this way).
 */
final class LegacyItemTag extends CompoundTag {
    private static final String UNBREAKABLE = "Unbreakable";
    private static final String CUSTOM_MODEL_DATA = "CustomModelData";
    private static final java.lang.reflect.Field TAGS;

    static {
        try {
            TAGS = CompoundTag.class.getDeclaredField("tags");
            TAGS.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private final ItemStack stack;

    @SuppressWarnings("unchecked")
    private LegacyItemTag(ItemStack stack, Map<String, Tag> live) {
        super(live);
        this.stack = stack;
    }

    /** A view sharing the live compound's entries */
    @SuppressWarnings("unchecked")
    static CompoundTag of(ItemStack stack, CompoundTag live) {
        try {
            return new LegacyItemTag(stack, (Map<String, Tag>) TAGS.get(live));
        } catch (IllegalAccessException e) {
            return live;
        }
    }

    private void apply(String key, Tag value) {
        if (key.equals(UNBREAKABLE)) {
            if (value instanceof NumericTag n && n.getAsByte() != 0) {
                stack.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            } else {
                stack.remove(DataComponents.UNBREAKABLE);
            }
        } else if (key.equals(CUSTOM_MODEL_DATA)) {
            if (value instanceof NumericTag n) {
                stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(n.getAsInt()));
            } else {
                stack.remove(DataComponents.CUSTOM_MODEL_DATA);
            }
        }
    }

    /** A whole tag set on the stack: its mapped keys act on the components */
    static void applyAll(ItemStack stack, CompoundTag tag) {
        LegacyItemTag view = new LegacyItemTag(stack, new java.util.HashMap<>());
        for (String key : new String[] {UNBREAKABLE, CUSTOM_MODEL_DATA}) {
            if (tag.contains(key)) {
                view.apply(key, tag.get(key));
            }
        }
    }

    private static boolean mapped(String key) {
        return key.equals(UNBREAKABLE) || key.equals(CUSTOM_MODEL_DATA);
    }

    @Override
    public Tag put(String key, Tag value) {
        Tag old = super.put(key, value);
        if (mapped(key)) {
            apply(key, value);
        }
        return old;
    }

    @Override
    public void putByte(String key, byte value) {
        super.putByte(key, value);
        if (mapped(key)) {
            apply(key, get(key));
        }
    }

    @Override
    public void putInt(String key, int value) {
        super.putInt(key, value);
        if (mapped(key)) {
            apply(key, get(key));
        }
    }

    @Override
    public void putBoolean(String key, boolean value) {
        super.putBoolean(key, value);
        if (mapped(key)) {
            apply(key, get(key));
        }
    }

    @Override
    public void remove(String key) {
        super.remove(key);
        if (mapped(key)) {
            apply(key, null);
        }
    }

    @Override
    public boolean getBoolean(String key) {
        if (key.equals(UNBREAKABLE) && !super.contains(key)) {
            return stack.has(DataComponents.UNBREAKABLE);
        }
        return super.getBoolean(key);
    }

    @Override
    public int getInt(String key) {
        if (key.equals(CUSTOM_MODEL_DATA) && !super.contains(key)) {
            CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
            return data == null ? 0 : data.value();
        }
        return super.getInt(key);
    }
}
