package neotinkers.legacy.mc;

import com.google.common.collect.ImmutableMap;
import neotinkers.legacy.forge.common.util.LazyOptional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;

import java.util.function.Supplier;

/** Block and block entity calls that changed in 1.21.1. */
public final class LegacyBlocks {
    private LegacyBlocks() {
    }

    /** {@code LecternBlock.tryPlaceBook}: 1.21.1 takes a living entity (or none) instead of any entity. */
    public static boolean tryPlaceBook(Entity entity, Level level, BlockPos pos, BlockState state, ItemStack book) {
        return LecternBlock.tryPlaceBook(entity instanceof LivingEntity living ? living : null, level, pos, state, book);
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

    /* blocks whose constructors changed */

    public static BlockState stateOf(Supplier<BlockState> state) {
        return state.get();
    }

    public static StairBlock stairBlock(Supplier<BlockState> state, BlockBehaviour.Properties properties) {
        return new StairBlock(state.get(), properties);
    }

    public static DropExperienceBlock dropExperienceBlock(BlockBehaviour.Properties properties, IntProvider xp) {
        return new DropExperienceBlock(xp, properties);
    }

    /* containers */

    public static void loadAllItems(CompoundTag tag, NonNullList<ItemStack> items) {
        ContainerHelper.loadAllItems(tag, items, LegacyContext.registries());
    }

    public static CompoundTag saveAllItems(CompoundTag tag, NonNullList<ItemStack> items) {
        return ContainerHelper.saveAllItems(tag, items, LegacyContext.registries());
    }

    public static CompoundTag saveAllItems(CompoundTag tag, NonNullList<ItemStack> items, boolean alwaysPutTag) {
        return ContainerHelper.saveAllItems(tag, items, alwaysPutTag, LegacyContext.registries());
    }

    /** 1.21.1 made getItems abstract; 1.20.1 container block entities answer through their own slot methods */
    public static NonNullList<ItemStack> getItems(BaseContainerBlockEntity be) {
        NonNullList<ItemStack> out = NonNullList.withSize(be.getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < out.size(); i++) {
            out.set(i, be.getItem(i));
        }
        return out;
    }

    public static void setItems(BaseContainerBlockEntity be, NonNullList<ItemStack> items) {
        for (int i = 0; i < items.size() && i < be.getContainerSize(); i++) {
            be.setItem(i, items.get(i));
        }
    }

    private static java.lang.reflect.Field containerName;

    /** 1.21.1 keeps the custom name as a component; 1.20.1 code set it directly */
    public static void setCustomName(BaseContainerBlockEntity be, Component name) {
        try {
            if (containerName == null) {
                java.lang.reflect.Field f = BaseContainerBlockEntity.class.getDeclaredField("name");
                f.setAccessible(true);
                containerName = f;
            }
            containerName.set(be, name);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // name stays the default
        }
    }

    /** NeoForge does not cache capabilities on block entities: nothing to revive */
    public static void reviveCaps(BlockEntity be) {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static LazyOptional[] sidedWrappers(WorldlyContainer container, Direction... sides) {
        LazyOptional[] out = new LazyOptional[sides.length];
        for (int i = 0; i < sides.length; i++) {
            Direction side = sides[i];
            out[i] = LazyOptional.of(() -> new SidedInvWrapper(container, side));
        }
        return out;
    }

    /* structures and positions */

    public static StructurePlaceSettings setKeepLiquids(StructurePlaceSettings settings, boolean keep) {
        return settings.setLiquidSettings(keep ? LiquidSettings.APPLY_WATERLOGGING : LiquidSettings.IGNORE_WATERLOGGING);
    }

    /** 1.20.1 wrote block positions as an X/Y/Z compound */
    public static CompoundTag writeBlockPos(BlockPos pos) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("X", pos.getX());
        tag.putInt("Y", pos.getY());
        tag.putInt("Z", pos.getZ());
        return tag;
    }

    public static BlockPos readBlockPos(CompoundTag tag) {
        return new BlockPos(tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z"));
    }

    /** 1.20.1's {@code playerWillDestroy} returned nothing; 1.21.1 returns the state the block had */
    public static void playerWillDestroy(net.minecraft.world.level.block.Block block, net.minecraft.world.level.Level level, BlockPos pos,
                                         BlockState state, net.minecraft.world.entity.player.Player player) {
        block.playerWillDestroy(level, pos, state, player);
    }

    /** 1.20.1's {@code isValidBonemealTarget} also took whether the level is a client level, 1.21.1 reads it from the level */
    public static boolean isValidBonemealTarget(net.minecraft.world.level.block.BonemealableBlock block, net.minecraft.world.level.LevelReader level,
                                                BlockPos pos, BlockState state, boolean client) {
        return block.isValidBonemealTarget(level, pos, state);
    }

    /** The "is client" argument 1.20.1 passed to {@code isValidBonemealTarget} */
    public static boolean isClientSide(net.minecraft.world.level.LevelReader level) {
        return level.isClientSide();
    }

    /** The arguments of Forge's {@code FlowerBlock(effect supplier, seconds, properties)} while they are adapted */
    public record FlowerArgs(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, float seconds,
                             net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
    }

    @SuppressWarnings("unchecked")
    public static FlowerArgs flowerArgs(java.util.function.Supplier<?> effect, int seconds, net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
        // registry suppliers are holders already (and may not be bound yet while blocks register)
        net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> holder = effect instanceof net.minecraft.core.Holder<?> h
                ? (net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>) h
                : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder((net.minecraft.world.effect.MobEffect) effect.get());
        return new FlowerArgs(holder, seconds, properties);
    }

    public static net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> flowerEffect(FlowerArgs args) {
        return args.effect();
    }

    public static float flowerSeconds(FlowerArgs args) {
        return args.seconds();
    }

    public static net.minecraft.world.level.block.state.BlockBehaviour.Properties flowerProperties(FlowerArgs args) {
        return args.properties();
    }

    public static net.minecraft.world.level.block.FlowerBlock flowerBlock(java.util.function.Supplier<?> effect, int seconds,
                                                                         net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
        FlowerArgs a = flowerArgs(effect, seconds, properties);
        return new net.minecraft.world.level.block.FlowerBlock(a.effect(), a.seconds(), a.properties());
    }

    /** {@code Block.getCloneItemStack} takes a LevelReader in 1.21.1. */
    public static ItemStack cloneItemStack(net.minecraft.world.level.block.Block block, net.minecraft.world.level.BlockGetter getter,
                                           net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        net.minecraft.world.level.LevelReader reader = levelReader(getter);
        return reader != null ? block.getCloneItemStack(reader, pos, state) : new ItemStack(block);
    }

    /** A block getter as a level reader, for 1.21.1 methods that need one; null when it is not one. */
    public static net.minecraft.world.level.LevelReader levelReader(net.minecraft.world.level.BlockGetter getter) {
        return getter instanceof net.minecraft.world.level.LevelReader reader ? reader : null;
    }
}
