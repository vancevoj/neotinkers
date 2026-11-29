/*
 * Ported from JSON More 1.20.1 (https://github.com/Qikahome/JsonMore) by Qikahome, MIT license, to NeoForge 1.21.1,
 * JSON Things 0.13.7 and Neo Tinkers' by the Neo Tinkers' addon bridge. JSON More for 1.21.1 dropped its Tinkers and
 * Mantle parts; 1.20.1 JSON Things addons that use them (Tinkers' Useful Items) get them from here.
 */
package neotinkers.legacy.compat.jsonmore;

import dev.gigaherz.jsonthings.things.IFlexBlock;
import dev.gigaherz.jsonthings.things.events.FlexEventContext;
import dev.gigaherz.jsonthings.things.events.FlexEventHandler;
import dev.gigaherz.jsonthings.things.events.FlexEventType;
import dev.gigaherz.jsonthings.things.shapes.DynamicShape;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import slimeknights.tconstruct.smeltery.block.component.SearedTankBlock;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/** {@code jsonmore:fluid_tank}: a Tinkers tank of the JSON's capacity, using Neo Tinkers' tank block entity. */
public class FlexFluidTankBlock extends SearedTankBlock implements IFlexBlock {
    @SuppressWarnings("rawtypes")
    private final Map<FlexEventType, FlexEventHandler> eventHandlers = new HashMap<>();
    private DynamicShape generalShape;
    private DynamicShape collisionShape;
    private DynamicShape raytraceShape;
    private DynamicShape renderShape;

    public FlexFluidTankBlock(BlockBehaviour.Properties properties, int capacity, Map<Property<?>, Comparable<?>> defaults, PushReaction pushReaction) {
        super(properties, capacity, pushReaction);
        if (!defaults.isEmpty()) {
            BlockState def = getStateDefinition().any();
            for (Map.Entry<Property<?>, Comparable<?>> e : defaults.entrySet()) {
                def = with(def, e.getKey(), e.getValue());
            }
            registerDefaultState(def);
        }
        // the tank block entity of Neo Tinkers' must accept this block
        neotinkers.legacy.mc.LegacyBlockEntityTypes.addValidBlock(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("tconstruct", "tank"), this);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState with(BlockState state, Property property, Comparable value) {
        return state.setValue(property, value);
    }

    @Override
    public <T> void addEventHandler(FlexEventType<T> event, FlexEventHandler<T> handler) {
        eventHandlers.put(event, handler);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> FlexEventHandler<T> getEventHandler(FlexEventType<T> event) {
        return eventHandlers.get(event);
    }

    @Override
    public void setGeneralShape(@Nullable DynamicShape shape) {
        this.generalShape = shape;
    }

    @Override
    public void setCollisionShape(@Nullable DynamicShape shape) {
        this.collisionShape = shape;
    }

    @Override
    public void setRaytraceShape(@Nullable DynamicShape shape) {
        this.raytraceShape = shape;
    }

    @Override
    public void setRenderShape(@Nullable DynamicShape shape) {
        this.renderShape = shape;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return generalShape != null ? generalShape.getShape(state) : super.getShape(state, level, pos, context);
    }

    @Override
    public VoxelShape getInteractionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return raytraceShape != null ? raytraceShape.getShape(state) : super.getInteractionShape(state, level, pos);
    }

    @Override
    public VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return collisionShape != null ? collisionShape.getShape(state) : super.getBlockSupportShape(state, level, pos);
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return renderShape != null ? renderShape.getShape(state) : super.getOcclusionShape(state, level, pos);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return runEvent(FlexEventType.USE_BLOCK_WITHOUT_ITEM, FlexEventContext.of(level, pos, state).with(FlexEventContext.USER, player).withRayTrace(hit),
                () -> super.useWithoutItem(state, level, pos, player, hit));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return runEvent(FlexEventType.USE_BLOCK_WITH_ITEM, FlexEventContext.of(level, pos, state).with(FlexEventContext.USER, player).withRayTrace(hit),
                () -> super.useItemOn(stack, state, level, pos, player, hand, hit));
    }
}
