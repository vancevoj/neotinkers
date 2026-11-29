package neotinkers.legacy.mc;

import com.google.common.collect.ImmutableMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;

import java.util.function.Supplier;

/** Block and block entity calls that changed in 1.21.1. */
public final class LegacyBlocks {
    private LegacyBlocks() {
    }

    /** {@code use} was split into item and empty hand interactions; the bridged empty hand one is the main hand. */
    public static InteractionHand mainHand() {
        return InteractionHand.MAIN_HAND;
    }

    private static HolderLookup.Provider registries(BlockEntity be) {
        return be.getLevel() != null ? be.getLevel().registryAccess() : LegacyContext.registries();
    }

    public static CompoundTag saveWithoutMetadata(BlockEntity be) {
        return be.saveWithoutMetadata(registries(be));
    }

    public static CompoundTag saveWithFullMetadata(BlockEntity be) {
        return be.saveWithFullMetadata(registries(be));
    }

    /** Forge's supplier constructor: fluids register before blocks, so the fluid exists when the block is built. */
    public static LiquidBlock liquidBlock(Supplier<? extends FlowingFluid> fluid, BlockBehaviour.Properties properties) {
        return new LiquidBlock(fluid.get(), properties);
    }

    /** Super constructor adapter: the fluid behind a Forge style supplier. */
    public static FlowingFluid fluidOf(Supplier<? extends FlowingFluid> fluid) {
        return fluid.get();
    }

    /** Super constructor adapter: 1.21.1 torches take a simple particle type. */
    public static SimpleParticleType flameOf(ParticleOptions particle) {
        return flame(particle);
    }

    private static SimpleParticleType flame(ParticleOptions particle) {
        return particle instanceof SimpleParticleType simple ? simple : ParticleTypes.FLAME;
    }

    public static TorchBlock torch(BlockBehaviour.Properties properties, ParticleOptions particle) {
        return new TorchBlock(flame(particle), properties);
    }

    public static WallTorchBlock wallTorch(BlockBehaviour.Properties properties, ParticleOptions particle) {
        return new WallTorchBlock(flame(particle), properties);
    }

    public static boolean canPlaceLiquid(LiquidBlockContainer container, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return container.canPlaceLiquid(null, level, pos, state, fluid);
    }

    public static ListTag createTag(SimpleContainer container) {
        return container.createTag(LegacyContext.registries());
    }

    public static void fromTag(SimpleContainer container, ListTag tag) {
        container.fromTag(tag, LegacyContext.registries());
    }

    /** 1.20.1 returned an ImmutableMap */
    public static ImmutableMap<Property<?>, Comparable<?>> getValues(StateHolder<?, ?> state) {
        return ImmutableMap.copyOf(state.getValues());
    }

    /* block entity NBT calls need the registries */

    public static CompoundTag getUpdateTag(BlockEntity be) {
        return be.getUpdateTag(registries(be));
    }

    public static void load(BlockEntity be, CompoundTag tag) {
        be.loadWithComponents(tag, registries(be));
    }

    public static CompoundTag saveWithId(BlockEntity be) {
        return be.saveWithId(registries(be));
    }

    /** 1.21.1 isPathfindable has no level or position: 1.20.1 overrides get an empty level at the origin */
    public static BlockGetter emptyGetter() {
        return EmptyBlockGetter.INSTANCE;
    }

    public static BlockPos zeroPos() {
        return BlockPos.ZERO;
    }
}
