/*
 * Ported from JSON More 1.20.1 (https://github.com/Qikahome/JsonMore) by Qikahome, MIT license, to NeoForge 1.21.1,
 * JSON Things 0.13.7 and Neo Tinkers' by the Neo Tinkers' addon bridge. JSON More for 1.21.1 dropped its Tinkers and
 * Mantle parts; 1.20.1 JSON Things addons that use them (Tinkers' Useful Items) get them from here.
 */
package neotinkers.legacy.compat.jsonmore;

import dev.gigaherz.jsonthings.things.builders.ItemBuilder;
import dev.gigaherz.jsonthings.things.events.FlexEventHandler;
import dev.gigaherz.jsonthings.things.events.FlexEventType;
import dev.gigaherz.jsonthings.things.events.IEventRunner;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import slimeknights.tconstruct.smeltery.item.CopperCanItem;

import javax.annotation.Nullable;
import java.util.List;

/** {@code jsonmore:copper_can}: a Tinkers copper can holding the JSON's capacity (an ingot, 90 mB, by default). */
public class FlexCanItem extends CopperCanItem implements IEventRunner {
    private final int capacity;
    private final FlexItemData flex;

    public FlexCanItem(Properties properties, ItemBuilder builder, int capacity) {
        super(properties);
        this.capacity = capacity;
        this.flex = new FlexItemData(builder);
        JsonMoreTinkers.CAN_ITEMS.add(this);
    }

    public int getCapacity() {
        return capacity;
    }

    @Override
    public <T> void addEventHandler(FlexEventType<T> event, FlexEventHandler<T> handler) {
        flex.eventHandlers.put(event, handler);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> FlexEventHandler<T> getEventHandler(FlexEventType<T> event) {
        return flex.eventHandlers.get(event);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return flex.use(this, level, player, hand, () -> super.use(level, player, hand));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return flex.useOn(this, context, () -> super.useOn(context));
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return flex.useAnimation(() -> super.getUseAnimation(stack));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return flex.useDuration(() -> super.getUseDuration(stack, entity));
    }

    @Override
    public boolean useOnRelease(ItemStack stack) {
        return flex.useOnRelease(() -> super.useOnRelease(stack));
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        flex.releaseUsing(this, stack, level, entity, timeLeft, () -> super.releaseUsing(stack, level, entity, timeLeft));
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        return flex.finishUsingItem(this, stack, level, entity, () -> super.finishUsingItem(stack, level, entity));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        flex.appendLore(tooltip);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        flex.inventoryTick(this, stack, level, entity, slot, selected, () -> super.inventoryTick(stack, level, entity, slot, selected));
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return flex.modifiers(super.getDefaultAttributeModifiers());
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
        return flex.canPerformAction(ability, () -> super.canPerformAction(stack, ability));
    }

    @Override
    public int getBurnTime(ItemStack stack, @Nullable RecipeType<?> type) {
        return flex.burnTime();
    }

    /** The can's fluid handler: like Neo Tinkers' copper can handler, with this can's capacity. */
    public static class FluidHandler implements IFluidHandlerItem {
        private final ItemStack container;
        private final int capacity;

        public FluidHandler(ItemStack container, int capacity) {
            this.container = container;
            this.capacity = capacity;
        }

        @Override
        public ItemStack getContainer() {
            return container;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return true;
        }

        /** scaled by the stack size, so a stack of cans cannot dupe fluid */
        private int capacity() {
            return capacity * container.getCount();
        }

        @Override
        public int getTankCapacity(int tank) {
            return capacity();
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return CopperCanItem.getFluid(container) == Fluids.EMPTY ? FluidStack.EMPTY : CopperCanItem.getFluidStack(container, capacity());
        }

        @Override
        public int fill(FluidStack resource, IFluidHandler.FluidAction action) {
            int cap = capacity();
            if (CopperCanItem.getFluid(container) != Fluids.EMPTY || resource.getAmount() < cap) {
                return 0;
            }
            if (action.execute()) {
                CopperCanItem.setFluid(container, resource);
            }
            return cap;
        }

        @Override
        public FluidStack drain(FluidStack resource, IFluidHandler.FluidAction action) {
            int cap = capacity();
            if (resource.isEmpty() || resource.getAmount() < cap) {
                return FluidStack.EMPTY;
            }
            Fluid fluid = CopperCanItem.getFluid(container);
            if (fluid == Fluids.EMPTY || fluid != resource.getFluid()) {
                return FluidStack.EMPTY;
            }
            FluidStack output = CopperCanItem.getFluidStack(container, cap);
            if (!FluidStack.isSameFluidSameComponents(resource, output)) {
                return FluidStack.EMPTY;
            }
            if (action.execute()) {
                CopperCanItem.setFluid(container, FluidStack.EMPTY);
            }
            return output;
        }

        @Override
        public FluidStack drain(int maxDrain, IFluidHandler.FluidAction action) {
            int cap = capacity();
            if (maxDrain < cap || CopperCanItem.getFluid(container) == Fluids.EMPTY) {
                return FluidStack.EMPTY;
            }
            FluidStack output = CopperCanItem.getFluidStack(container, cap);
            if (action.execute()) {
                CopperCanItem.setFluid(container, FluidStack.EMPTY);
            }
            return output;
        }
    }
}
