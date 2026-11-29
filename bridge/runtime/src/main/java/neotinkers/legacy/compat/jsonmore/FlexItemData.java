/*
 * Ported from JSON More 1.20.1 (https://github.com/Qikahome/JsonMore) by Qikahome, MIT license, to NeoForge 1.21.1,
 * JSON Things 0.13.7 and Neo Tinkers' by the Neo Tinkers' addon bridge. JSON More for 1.21.1 dropped its Tinkers and
 * Mantle parts; 1.20.1 JSON Things addons that use them (Tinkers' Useful Items) get them from here.
 */
package neotinkers.legacy.compat.jsonmore;

import dev.gigaherz.jsonthings.things.UseFinishMode;
import dev.gigaherz.jsonthings.things.builders.ItemBuilder;
import dev.gigaherz.jsonthings.things.events.FlexEventContext;
import dev.gigaherz.jsonthings.things.events.FlexEventHandler;
import dev.gigaherz.jsonthings.things.events.FlexEventType;
import dev.gigaherz.jsonthings.things.events.IEventRunner;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.ItemAbility;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * What JSON Things' FlexItem adds to an item (events, use animation and time, lore, extra attribute modifiers, item
 * abilities, burn time). JSON More's Tinkers items repeated it on top of their Tinkers base classes; here the three
 * item classes share it.
 */
final class FlexItemData {
    @SuppressWarnings("rawtypes")
    final Map<FlexEventType, FlexEventHandler> eventHandlers = new HashMap<>();
    private final UseAnim useAction;
    private final Integer useTime;
    private final UseFinishMode useFinishMode;
    private final List<MutableComponent> lore;
    private final Set<ItemAbility> toolActions;
    private final int burnTime;
    private final ItemAttributeModifiers extraModifiers;
    private ItemAttributeModifiers modifiers;

    FlexItemData(ItemBuilder builder) {
        this.useAction = builder.getUseAnim();
        this.useTime = builder.getUseTime();
        this.useFinishMode = builder.getUseFinishMode();
        this.extraModifiers = builder.getAttributeModifiers();
        this.lore = builder.getLore();
        this.toolActions = builder.getToolActions();
        Integer burn = builder.getBurnDuration();
        this.burnTime = burn == null ? 0 : burn;
    }

    /** The item's own default modifiers plus the ones the JSON adds, as JSON Things does (built once). */
    ItemAttributeModifiers modifiers(ItemAttributeModifiers defaults) {
        if (modifiers == null) {
            if (defaults.modifiers().isEmpty()) {
                modifiers = extraModifiers;
            } else {
                ItemAttributeModifiers.Builder b = ItemAttributeModifiers.builder();
                for (ItemAttributeModifiers.Entry e : defaults.modifiers()) {
                    b.add(e.attribute(), e.modifier(), e.slot());
                }
                for (ItemAttributeModifiers.Entry e : extraModifiers.modifiers()) {
                    b.add(e.attribute(), e.modifier(), e.slot());
                }
                modifiers = b.build();
            }
        }
        return modifiers;
    }

    InteractionResultHolder<ItemStack> use(IEventRunner runner, Level level, Player player, InteractionHand hand,
                                           Supplier<InteractionResultHolder<ItemStack>> parent) {
        ItemStack held = player.getItemInHand(hand);
        if (useTime != null && useTime > 0) {
            return runner.runEvent(FlexEventType.BEGIN_USING_ITEM, FlexEventContext.of(level, player, hand, held), () -> {
                player.startUsingItem(hand);
                return InteractionResultHolder.consume(held);
            });
        }
        return runner.runEvent(FlexEventType.USE_ITEM_ON_AIR, FlexEventContext.of(level, player, hand, held), parent);
    }

    InteractionResult useOn(IEventRunner runner, UseOnContext context, Supplier<InteractionResult> parent) {
        ItemStack held = context.getItemInHand();
        InteractionResultHolder<ItemStack> result = runner.runEvent(FlexEventType.USE_ITEM_ON_BLOCK, FlexEventContext.of(context),
                () -> new InteractionResultHolder<>(parent.get(), held));
        if (result.getObject() != held && context.getPlayer() != null) {
            context.getPlayer().setItemInHand(context.getHand(), result.getObject());
        }
        return result.getResult();
    }

    UseAnim useAnimation(Supplier<UseAnim> parent) {
        return useAction != null ? useAction : parent.get();
    }

    int useDuration(IntSupplier parent) {
        return useTime != null ? useTime : parent.getAsInt();
    }

    boolean useOnRelease(Supplier<Boolean> parent) {
        return useFinishMode != null ? useFinishMode.isUseOnRelease() : parent.get();
    }

    void releaseUsing(IEventRunner runner, ItemStack stack, Level level, LivingEntity entity, int timeLeft, Runnable parent) {
        runner.runEvent(FlexEventType.STOPPED_USING, FlexEventContext.of(level, entity, stack).with(FlexEventContext.TIME_LEFT, timeLeft), () -> {
            parent.run();
            return null;
        });
    }

    ItemStack finishUsingItem(IEventRunner runner, ItemStack held, Level level, LivingEntity entity, Supplier<ItemStack> parent) {
        InteractionResultHolder<ItemStack> result = runner.runEvent(FlexEventType.END_USING, FlexEventContext.of(level, entity, held),
                () -> InteractionResultHolder.success(parent.get()));
        return result.getResult() != InteractionResult.SUCCESS ? result.getObject()
                : runner.runEvent(FlexEventType.USE_ITEM_ON_AIR, FlexEventContext.of(level, entity, held), () -> result).getObject();
    }

    void appendLore(List<Component> tooltip) {
        if (lore != null) {
            tooltip.addAll(lore);
        }
    }

    void inventoryTick(IEventRunner runner, ItemStack stack, Level level, Entity entity, int slot, boolean selected, Runnable parent) {
        ItemStack result = runner.runEvent(FlexEventType.UPDATE,
                FlexEventContext.of(level, entity, stack).with(FlexEventContext.SLOT, slot).with(FlexEventContext.SELECTED, selected), () -> {
                    parent.run();
                    return stack;
                });
        if (result != stack) {
            entity.getSlot(slot).set(result);
        }
    }

    boolean canPerformAction(ItemAbility ability, Supplier<Boolean> parent) {
        return toolActions != null ? toolActions.contains(ability) : parent.get();
    }

    int burnTime() {
        return burnTime;
    }
}
