package neotinkers.legacy.mc;

import net.minecraft.advancements.critereon.EnchantmentPredicate;
import net.minecraft.advancements.critereon.ItemEnchantmentsPredicate;
import net.minecraft.advancements.critereon.ItemSubPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 1.20.1 loot and item predicate shapes for translated mixins: enchantment predicates named one enchantment and item
 * predicates checked them directly; 1.21.1 checks them in an enchantments sub predicate with holder sets.
 */
public final class LegacyItemPredicates {
    /** Stands for a sub predicate that checks no enchantment */
    private static final EnchantmentPredicate NONE = new EnchantmentPredicate(Optional.empty(), MinMaxBounds.Ints.ANY);
    private static final java.lang.reflect.Method ENCHANTMENTS;

    static {
        try {
            ENCHANTMENTS = ItemEnchantmentsPredicate.class.getDeclaredMethod("enchantments");
            ENCHANTMENTS.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private LegacyItemPredicates() {
    }

    /** A holder's enchantment */
    public static Enchantment enchantmentOf(Holder<Enchantment> holder) {
        return holder == null ? null : holder.value();
    }

    /** 1.20.1 {@code EnchantmentPredicate.enchantment}: the one enchantment it names, or null */
    public static Enchantment enchantmentOf(EnchantmentPredicate predicate) {
        Optional<HolderSet<Enchantment>> set = predicate.enchantments();
        return set.isPresent() && set.get().size() == 1 ? set.get().get(0).value() : null;
    }

    /** The enchantment predicate a 1.21.1 sub predicate checks (its first), or one naming nothing */
    @SuppressWarnings("unchecked")
    public static EnchantmentPredicate enchantmentPredicateOf(ItemSubPredicate predicate) {
        if (predicate instanceof ItemEnchantmentsPredicate e) {
            try {
                List<EnchantmentPredicate> list = (List<EnchantmentPredicate>) ENCHANTMENTS.invoke(e);
                if (!list.isEmpty()) {
                    return list.get(0);
                }
            } catch (ReflectiveOperationException ignored) {
            }
        }
        return NONE;
    }

    /** 1.20.1 enchantment map of a stack */
    public static Map<Enchantment, Integer> enchantmentMap(ItemStack stack) {
        Map<Enchantment, Integer> out = new LinkedHashMap<>();
        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        for (var entry : enchantments.entrySet()) {
            out.put(entry.getKey().value(), entry.getIntValue());
        }
        return out;
    }
}
