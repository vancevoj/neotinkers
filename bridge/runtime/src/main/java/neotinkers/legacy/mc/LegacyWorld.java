package neotinkers.legacy.mc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.neoforge.common.util.TriState;
import neotinkers.legacy.forge.common.util.LazyOptional;
import neotinkers.legacy.forge.eventbus.api.EventResult;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** 1.20.1 world, effect, projectile and event calls that changed shape in 1.21.1 (Tinker's Newlife). */
public final class LegacyWorld {
    private LegacyWorld() {
    }

    /** MobEffectInstance.save(tag) wrote into the tag; 1.21.1 returns a new one */
    public static CompoundTag saveEffect(MobEffectInstance instance, CompoundTag tag) {
        Tag saved = instance.save();
        if (saved instanceof CompoundTag compound) {
            tag.merge(compound);
        }
        return tag;
    }

    /** The 1.20.1 constructor with Forge's factor data: 1.21.1 keeps blending state inside the instance */
    public static MobEffectInstance effectInstance(MobEffect effect, int duration, int amplifier, boolean ambient, boolean visible,
                                                   boolean showIcon, MobEffectInstance hidden, Optional<?> factorData) {
        return new MobEffectInstance(LegacyEffects.holder(effect), duration, amplifier, ambient, visible, showIcon, hidden);
    }

    /** The effect update packet blends like vanilla's own when an effect is added */
    public static ClientboundUpdateMobEffectPacket effectPacket(int entityId, MobEffectInstance instance) {
        return new ClientboundUpdateMobEffectPacket(entityId, instance, true);
    }

    /** A 1.20.1 arrow shot by an entity: it picks up as a plain arrow, as it did */
    public static Arrow arrow(Level level, LivingEntity shooter) {
        return new Arrow(level, shooter, new ItemStack(Items.ARROW), null);
    }

    public static boolean isRecordPlaying(JukeboxBlockEntity jukebox) {
        return jukebox.getSongPlayer().isPlaying();
    }

    public static SoundEvent soulEscape() {
        return SoundEvents.SOUL_ESCAPE.value();
    }

    /** Forge's per effect attribute modifiers, at amplifier 0 */
    public static Map<Attribute, AttributeModifier> attributeModifiers(MobEffect effect) {
        Map<Attribute, AttributeModifier> out = new LinkedHashMap<>();
        effect.createModifiers(0, (attribute, modifier) -> out.put(attribute.value(), modifier));
        return out;
    }

    /** 1.21.1 has no such block property (blocks override their destroy effects instead): the block keeps its particles */
    public static BlockBehaviour.Properties noParticlesOnBreak(BlockBehaviour.Properties properties) {
        return properties;
    }

    public static StructureStart getStructureWithPieceAt(StructureManager manager, BlockPos pos, ResourceKey<Structure> key) {
        return manager.getStructureWithPieceAt(pos, (Holder<Structure> holder) -> holder.is(key));
    }

    /** Structure.simpleCodec returns a MapCodec now; StructureType's codec lambda turns it back (samret rule) */
    public static <S extends Structure> com.mojang.serialization.Codec<S> structureCodec(Function<Structure.StructureSettings, S> factory) {
        return Structure.simpleCodec(factory).codec();
    }

    public static LazyOptional<net.neoforged.neoforge.fluids.capability.IFluidHandler> fluidHandler(Level level, BlockPos pos, Direction side) {
        Optional<net.neoforged.neoforge.fluids.capability.IFluidHandler> handler = net.neoforged.neoforge.fluids.FluidUtil.getFluidHandler(level, pos, side);
        return handler.isPresent() ? LazyOptional.of(handler::get) : LazyOptional.empty();
    }

    public static LazyOptional<net.neoforged.neoforge.fluids.capability.IFluidHandlerItem> fluidHandler(ItemStack stack) {
        Optional<net.neoforged.neoforge.fluids.capability.IFluidHandlerItem> handler = net.neoforged.neoforge.fluids.FluidUtil.getFluidHandler(stack);
        return handler.isPresent() ? LazyOptional.of(handler::get) : LazyOptional.empty();
    }

    /** Forge used the cancellation result of a left click on a block for nothing; NeoForge has none */
    public static void setCancellationResult(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock event, net.minecraft.world.InteractionResult result) {
    }

    public static EventResult getUseBlock(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        return toResult(event.getUseBlock());
    }

    public static void setUseBlock(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event, EventResult result) {
        event.setUseBlock(toTriState(result));
    }

    private static EventResult toResult(TriState state) {
        return state == TriState.TRUE ? EventResult.ALLOW : state == TriState.FALSE ? EventResult.DENY : EventResult.DEFAULT;
    }

    private static TriState toTriState(EventResult result) {
        return result == EventResult.ALLOW ? TriState.TRUE : result == EventResult.DENY ? TriState.FALSE : TriState.DEFAULT;
    }

    /** Another block's 1.20.1 use(): 1.21.1 tries useItemOn with the held item, then useWithoutItem, as the game does */
    public static net.minecraft.world.InteractionResult use(net.minecraft.world.level.block.Block block, net.minecraft.world.level.block.state.BlockState state, Level level,
                                                            BlockPos pos, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand,
                                                            net.minecraft.world.phys.BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        net.minecraft.world.ItemInteractionResult withItem = state.useItemOn(stack, level, player, hand, hit);
        if (withItem.consumesAction()) {
            return withItem.result();
        }
        if (withItem == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
            return state.useWithoutItem(level, player, hit);
        }
        return net.minecraft.world.InteractionResult.PASS;
    }

    /** super.use() from a legacy block whose parent is Block: 1.20.1 Block.use returned PASS */
    public static net.minecraft.world.InteractionResult useDefault(net.minecraft.world.level.block.Block block, net.minecraft.world.level.block.state.BlockState state, Level level,
                                                                   BlockPos pos, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand,
                                                                   net.minecraft.world.phys.BlockHitResult hit) {
        return net.minecraft.world.InteractionResult.PASS;
    }

    /** Item capability providers are gone (capabilities register per item type); Forge's default provided none for most items */
    public static neotinkers.legacy.forge.common.capabilities.ICapabilityProvider initCapabilities(net.neoforged.neoforge.common.extensions.IItemExtension item, ItemStack stack, CompoundTag nbt) {
        return null;
    }

    /**
     * Forge's impact results on NeoForge's cancellable impact event: SKIP_ENTITY cancels (the projectile passes on),
     * STOP_AT_CURRENT keeps the hit and stops piercing, STOP_AT_CURRENT_NO_DAMAGE cancels the hit and stops the projectile.
     */
    public static void setImpactResult(net.neoforged.neoforge.event.entity.ProjectileImpactEvent event, neotinkers.legacy.forge.event.entity.ImpactResult result) {
        net.minecraft.world.entity.projectile.Projectile projectile = event.getProjectile();
        switch (result == null ? neotinkers.legacy.forge.event.entity.ImpactResult.DEFAULT : result) {
            case DEFAULT -> event.setCanceled(false);
            case SKIP_ENTITY -> event.setCanceled(true);
            case STOP_AT_CURRENT -> {
                event.setCanceled(false);
                if (projectile instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow) {
                    LegacyEntity.setPierceLevel(arrow, (byte) 0);
                }
            }
            case STOP_AT_CURRENT_NO_DAMAGE -> {
                event.setCanceled(true);
                projectile.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            }
        }
    }

    /** Forge's firePlayerItemPickupEvent (after a pickup) is NeoForge's item pickup Post event */
    public static void firePlayerItemPickupEvent(net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.item.ItemEntity item, ItemStack stack) {
        net.neoforged.neoforge.event.EventHooks.fireItemPickupPost(item, player, stack);
    }

    /** The item of a stack, as a converter for translated mixins */
    public static net.minecraft.world.item.Item itemOf(ItemStack stack) {
        return stack.getItem();
    }

    /** 1.20.1 {@code BlockState.use(level, player, hand, hit)}: the 1.21.1 item use, then the plain block use */
    public static net.minecraft.world.InteractionResult stateUse(net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase state, Level level,
                                                                 net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand,
                                                                 net.minecraft.world.phys.BlockHitResult hit) {
        return use(state.getBlock(), (net.minecraft.world.level.block.state.BlockState) state, level, hit.getBlockPos(), player, hand, hit);
    }

    /** {@code PositionalRandomFactory.fromSeed(seed)} for a 1.20.1 factory, as vanilla's legacy factory does it */
    public static net.minecraft.util.RandomSource positionalFromSeed(net.minecraft.world.level.levelgen.PositionalRandomFactory factory, long seed) {
        return new net.minecraft.world.level.levelgen.LegacyRandomSource(seed);
    }
}
