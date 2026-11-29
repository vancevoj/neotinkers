package neotinkers.legacy.forge.event;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ItemLike;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import java.util.function.Supplier;

/** Members of NeoForge events that exist under the same class name as in Forge but changed shape. */
public final class LegacyEventMembers {
    private LegacyEventMembers() {
    }

    /** {@code AnvilUpdateEvent.setCost(int)}: the cost is a long now. */
    public static void setCost(AnvilUpdateEvent event, int cost) {
        event.setCost(cost);
    }

    /**
     * {@code LivingDropsEvent.getLootingLevel()}: looting is a data driven enchantment in 1.21.1 and no longer part of
     * the event; this is the looting level of the killer, which is what Forge passed by default.
     */
    public static int getLootingLevel(LivingDropsEvent event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity killer)) {
            return 0;
        }
        return killer.level().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(Enchantments.LOOTING)
                .map(looting -> EnchantmentHelper.getEnchantmentLevel(looting, killer)).orElse(0);
    }

    /** {@code EntityAttributeModificationEvent.add(EntityType, Attribute, double)}: attributes are holders now. */
    @SuppressWarnings("unchecked")
    public static void add(EntityAttributeModificationEvent event, EntityType<?> type, Attribute attribute, double value) {
        event.add((EntityType<? extends LivingEntity>) type, BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute), value);
    }

    /** {@code EntityAttributeModificationEvent.add(EntityType, Attribute)}. */
    @SuppressWarnings("unchecked")
    public static void add(EntityAttributeModificationEvent event, EntityType<?> type, Attribute attribute) {
        event.add((EntityType<? extends LivingEntity>) type, BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute));
    }

    /** Forge's creative tab event took suppliers (registry objects) */
    public static void accept(BuildCreativeModeTabContentsEvent event, Supplier<? extends ItemLike> item) {
        event.accept(item.get());
    }

    public static void accept(BuildCreativeModeTabContentsEvent event, Supplier<? extends ItemLike> item, CreativeModeTab.TabVisibility visibility) {
        event.accept(item.get(), visibility);
    }

    /** Forge's register(name, value) used the namespace of the mod handling the event */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void register(RegisterEvent.RegisterHelper helper, String name, Object value) {
        helper.register(ResourceLocation.fromNamespaceAndPath(ModLoadingContext.get().getActiveNamespace(), name), value);
    }
}
