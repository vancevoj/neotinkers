package neotinkers.legacy.mc;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Stands in for the 1.20.1 {@code PotionUtils}, which became the {@code minecraft:potion_contents} component. */
public final class PotionUtils {
    private PotionUtils() {
    }

    private static PotionContents contents(ItemStack stack) {
        return stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
    }

    /** The potion of a stack, or the empty potion as in 1.20.1. */
    public static Potion getPotion(ItemStack stack) {
        return contents(stack).potion().map(Holder::value).orElseGet(() -> Potions.WATER.value() == null ? null : emptyPotion());
    }

    private static Potion emptyPotion() {
        // 1.20.1 returned Potions.EMPTY for stacks without a potion; 1.21.1 has no such potion, water is the closest
        return Potions.WATER.value();
    }

    /** Potion effects plus custom effects. */
    public static List<MobEffectInstance> getMobEffects(ItemStack stack) {
        List<MobEffectInstance> out = new ArrayList<>();
        contents(stack).getAllEffects().forEach(out::add);
        return out;
    }

    public static List<MobEffectInstance> getCustomEffects(ItemStack stack) {
        return new ArrayList<>(contents(stack).customEffects());
    }

    public static ItemStack setPotion(ItemStack stack, Potion potion) {
        if (potion == LegacyEffects.EMPTY_POTION) {
            PotionContents c = contents(stack);
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(java.util.Optional.empty(), c.customColor(), c.customEffects()));
            return stack;
        }
        stack.set(DataComponents.POTION_CONTENTS, contents(stack).withPotion(BuiltInRegistries.POTION.wrapAsHolder(potion)));
        return stack;
    }

    public static ItemStack setCustomEffects(ItemStack stack, Collection<MobEffectInstance> effects) {
        PotionContents c = contents(stack);
        List<MobEffectInstance> all = new ArrayList<>(c.customEffects());
        all.addAll(effects);
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(c.potion(), c.customColor(), all));
        return stack;
    }

    public static int getColor(ItemStack stack) {
        return contents(stack).getColor();
    }

    /** {@code PotionUtils.addPotionTooltip(effects, tooltip, durationFactor)} */
    public static void addPotionTooltip(List<MobEffectInstance> effects, List<net.minecraft.network.chat.Component> tooltip, float durationFactor) {
        PotionContents.addPotionTooltip(effects, tooltip::add, durationFactor, 20.0F);
    }
}
