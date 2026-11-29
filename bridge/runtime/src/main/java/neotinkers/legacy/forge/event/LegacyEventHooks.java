package neotinkers.legacy.forge.event;

import neotinkers.legacy.forge.event.entity.ImpactResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

/**
 * Forge's {@code ForgeEventFactory} is NeoForge's {@link EventHooks}; this class has the few factory methods NeoForge
 * dropped, rebuilt with the same meaning.
 */
public final class LegacyEventHooks {
    private LegacyEventHooks() {
    }

    /**
     * {@code onBucketUse}: posted Forge's {@code FillBucketEvent}, which NeoForge 21 removed, so no listener can take
     * over and the answer is always "not handled" (null), which makes the caller run its normal bucket logic.
     */
    @Nullable
    public static InteractionResultHolder<ItemStack> onBucketUse(Player player, Level level, ItemStack stack, @Nullable HitResult target) {
        return null;
    }

    /** {@code onProjectileImpactResult}: NeoForge's impact event is only cancellable; cancelled skips the entity. */
    public static ImpactResult onProjectileImpactResult(Projectile projectile, HitResult ray) {
        return EventHooks.onProjectileImpact(projectile, ray) ? ImpactResult.SKIP_ENTITY : ImpactResult.DEFAULT;
    }

    /** {@code onProjectileImpactResultNullable}: null when the impact was cancelled. */
    @Nullable
    public static ImpactResult onProjectileImpactResultNullable(Projectile projectile, HitResult ray) {
        return EventHooks.onProjectileImpact(projectile, ray) ? null : ImpactResult.DEFAULT;
    }

    /**
     * Forge's {@code onApplyBonemeal}: -1 when a listener stopped the bonemeal, 1 when a listener handled it, 0 to let
     * the block grow. NeoForge listeners that handle it cancel the event and mark it successful (and use the item).
     */
    public static int onApplyBonemeal(net.minecraft.world.entity.player.Player player, net.minecraft.world.level.Level level,
                                      net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state,
                                      net.minecraft.world.item.ItemStack stack) {
        net.neoforged.neoforge.event.entity.player.BonemealEvent event = EventHooks.fireBonemealEvent(player, level, pos, state, stack);
        if (event.isCanceled()) {
            return event.isSuccessful() ? 1 : -1;
        }
        return 0;
    }
}
