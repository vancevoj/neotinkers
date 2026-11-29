package neotinkers.legacy.forge.event;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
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

    /*
     * Forge's creative tab event kept one entry when an addon added the same stack twice; NeoForge's throws and the whole
     * tab fails. These keep the first one, as Forge did. Forge's event also took suppliers (registry objects).
     */

    public static void accept(BuildCreativeModeTabContentsEvent event, Supplier<? extends ItemLike> item) {
        accept(event, new ItemStack(item.get()), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }

    public static void accept(BuildCreativeModeTabContentsEvent event, Supplier<? extends ItemLike> item, CreativeModeTab.TabVisibility visibility) {
        accept(event, new ItemStack(item.get()), visibility);
    }

    public static void accept(BuildCreativeModeTabContentsEvent event, ItemLike item) {
        accept(event, new ItemStack(item), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }

    public static void accept(BuildCreativeModeTabContentsEvent event, ItemLike item, CreativeModeTab.TabVisibility visibility) {
        accept(event, new ItemStack(item), visibility);
    }

    public static void accept(BuildCreativeModeTabContentsEvent event, ItemStack stack) {
        accept(event, stack, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }

    public static void accept(BuildCreativeModeTabContentsEvent event, ItemStack stack, CreativeModeTab.TabVisibility visibility) {
        try {
            event.accept(stack, visibility);
        } catch (IllegalArgumentException e) {
            // already in the tab: Forge kept the first one
        }
    }

    public static void acceptAll(BuildCreativeModeTabContentsEvent event, java.util.Collection<ItemStack> stacks) {
        for (ItemStack stack : stacks) {
            accept(event, stack, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }

    /** Forge's register(name, value) used the namespace of the mod handling the event */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void register(RegisterEvent.RegisterHelper helper, String name, Object value) {
        helper.register(ResourceLocation.fromNamespaceAndPath(ModLoadingContext.get().getActiveNamespace(), name), value);
    }

    public static neotinkers.legacy.forge.common.util.MutableHashedLinkedMap getEntries(BuildCreativeModeTabContentsEvent event) {
        return neotinkers.legacy.forge.common.util.MutableHashedLinkedMap.of(event);
    }

    /*
     * BreakEvent experience: Forge let block break listeners set the experience the block drops. NeoForge moved the
     * experience to BlockDropsEvent, fired later in the same break, so the value set here is applied there.
     */
    private static final java.util.Map<Object, Integer> PENDING_EXP = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile boolean expListening;

    private static Object expKey(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos) {
        return java.util.List.of(level, pos.immutable());
    }

    public static void setExpToDrop(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event, int exp) {
        listenForExp();
        PENDING_EXP.put(expKey(event.getLevel(), event.getPos()), exp);
    }

    /** What the block would drop (Forge computed it when the event was made: nothing when the tool cannot harvest it). */
    public static int getExpToDrop(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        Integer set = PENDING_EXP.get(expKey(event.getLevel(), event.getPos()));
        if (set != null) {
            return set;
        }
        net.minecraft.world.entity.player.Player player = event.getPlayer();
        net.minecraft.world.level.block.state.BlockState state = event.getState();
        if (player == null || state.requiresCorrectToolForDrops() && !player.getMainHandItem().isCorrectToolForDrops(state)) {
            return 0;
        }
        return state.getExpDrop(event.getLevel(), event.getPos(), event.getLevel().getBlockEntity(event.getPos()), player, player.getMainHandItem());
    }

    private static synchronized void listenForExp() {
        if (expListening) {
            return;
        }
        expListening = true;
        net.neoforged.bus.api.IEventBus bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.bus.api.EventPriority.HIGH, false, net.neoforged.neoforge.event.level.BlockDropsEvent.class, e -> {
            Integer exp = PENDING_EXP.remove(expKey(e.getLevel(), e.getPos()));
            if (exp != null) {
                e.setDroppedExperience(exp);
            }
        });
        // a break that drops nothing (creative mode, cancelled) leaves its value behind: the break and its drops happen in one tick
        bus.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> PENDING_EXP.clear());
    }
}
