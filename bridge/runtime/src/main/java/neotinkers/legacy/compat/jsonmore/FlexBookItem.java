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
import net.minecraft.resources.ResourceLocation;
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
import net.neoforged.neoforge.common.ItemAbility;
import slimeknights.mantle.client.book.BookScreenOpener;
import slimeknights.mantle.item.AbstractBookItem;

import javax.annotation.Nullable;
import java.util.List;

/** {@code jsonmore:book}: a Mantle book defined by the item JSON (its repository and transformers, applied on the client). */
public class FlexBookItem extends AbstractBookItem implements IEventRunner {
    private final ResourceLocation bookId;
    private final FlexItemData flex;

    public FlexBookItem(Properties properties, ItemBuilder builder, ResourceLocation bookId) {
        super(properties);
        this.bookId = bookId;
        this.flex = new FlexItemData(builder);
    }

    @Override
    public BookScreenOpener getBook(ItemStack stack) {
        return JsonMoreBooks.get(bookId);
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
}
