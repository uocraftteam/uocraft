package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.computer.NetworkGraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/**
 * A thin cable lying on the floor. It wires together cables, servers, computers and tables on any of its sides.
 * There is no property for the bottom side: the cable already lies there.
 */
public final class NetworkCableBlock extends Block {
    public static final Map<Direction, BooleanProperty> ARMS = Map.of(
            Direction.NORTH, BlockStateProperties.NORTH,
            Direction.EAST, BlockStateProperties.EAST,
            Direction.SOUTH, BlockStateProperties.SOUTH,
            Direction.WEST, BlockStateProperties.WEST,
            Direction.UP, BlockStateProperties.UP);

    private static final VoxelShape CORE = Block.box(5, 0, 5, 11, 3, 11);
    private static final Map<Direction, VoxelShape> SHAPES = Map.of(
            Direction.NORTH, Block.box(5, 0, 0, 11, 3, 5),
            Direction.EAST, Block.box(11, 0, 5, 16, 3, 11),
            Direction.SOUTH, Block.box(5, 0, 11, 11, 3, 16),
            Direction.WEST, Block.box(0, 0, 5, 5, 3, 11),
            Direction.UP, Block.box(6, 3, 6, 10, 16, 10));

    public NetworkCableBlock(Properties properties) {
        super(properties);
        BlockState state = getStateDefinition().any();
        for (BooleanProperty arm : ARMS.values()) {
            state = state.setValue(arm, false);
        }
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH,
                BlockStateProperties.WEST, BlockStateProperties.UP);
    }

    private static boolean plugsInto(BlockState neighbor) {
        Block block = neighbor.getBlock();
        return block instanceof NetworkCableBlock || block instanceof ServerBlock || block instanceof ComputerBlock
                || block instanceof TableBlock;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (var arm : ARMS.entrySet()) {
            BlockPos neighbor = context.getClickedPos().relative(arm.getKey());
            state = state.setValue(arm.getValue(), plugsInto(context.getLevel().getBlockState(neighbor)));
        }
        return state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = CORE;
        for (var arm : ARMS.entrySet()) {
            if (state.getValue(arm.getValue())) {
                shape = Shapes.or(shape, SHAPES.get(arm.getKey()));
            }
        }
        return shape;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess scheduledTickAccess, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        scheduledTickAccess.scheduleTick(pos, this, 1); // The network may have changed
        BooleanProperty arm = ARMS.get(direction);
        return arm == null ? state : state.setValue(arm, plugsInto(neighborState));
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        NetworkGraph.changed(level);
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (!oldState.is(this)) {
            NetworkGraph.changed(level);
        }
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!oldState.is(this)) {
            // Blocks placed by commands do not go through getStateForPlacement
            BlockState wired = state;
            for (var arm : ARMS.entrySet()) {
                wired = wired.setValue(arm.getValue(), plugsInto(level.getBlockState(pos.relative(arm.getKey()))));
            }
            if (wired != state) {
                level.setBlock(pos, wired, Block.UPDATE_ALL);
            }
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        NetworkGraph.refresh(level, pos);
    }
}
