package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.os.OsLimits;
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
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A table that joins the tables facing the same way at its sides into one bench. A server next to any table of the
 * row gives network to all of them, and through them to the computers on top.
 */
public final class TableBlock extends HorizontalDirectionalBlock {
    /** Joined to the table clockwise (or counterclockwise) from {@link #FACING}, so that side has no legs. */
    public static final BooleanProperty JOINED_CW = BooleanProperty.create("joined_cw");
    public static final BooleanProperty JOINED_CCW = BooleanProperty.create("joined_ccw");
    public static final BooleanProperty NETWORK = BooleanProperty.create("network");

    private static final Map<Direction, VoxelShape> TOP = Shapes.rotateHorizontal(Shapes.or(
            Block.box(0, 14, 0, 16, 16, 16),
            Block.box(0, 8, 14, 16, 14, 15)));
    private static final Map<Direction, VoxelShape> LEGS_CW = Shapes.rotateHorizontal(Shapes.or(
            Block.box(14, 0, 1, 15, 14, 2),
            Block.box(14, 0, 13, 15, 14, 14)));
    private static final Map<Direction, VoxelShape> LEGS_CCW = Shapes.rotateHorizontal(Shapes.or(
            Block.box(1, 0, 1, 2, 14, 2),
            Block.box(1, 0, 13, 2, 14, 14)));

    public TableBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any()
                .setValue(FACING, Direction.NORTH)
                .setValue(JOINED_CW, false)
                .setValue(JOINED_CCW, false)
                .setValue(NETWORK, false));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction facing = state.getValue(FACING);
        VoxelShape shape = TOP.get(facing);
        if (!state.getValue(JOINED_CW)) {
            shape = Shapes.or(shape, LEGS_CW.get(facing));
        }
        if (!state.getValue(JOINED_CCW)) {
            shape = Shapes.or(shape, LEGS_CCW.get(facing));
        }
        return shape;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, JOINED_CW, JOINED_CCW, NETWORK);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();

        return this.defaultBlockState()
                .setValue(FACING, facing)
                .setValue(JOINED_CW, joins(level.getBlockState(pos.relative(facing.getClockWise())), facing))
                .setValue(JOINED_CCW, joins(level.getBlockState(pos.relative(facing.getCounterClockWise())), facing));
    }

    private boolean joins(BlockState other, Direction facing) {
        return other.is(this) && other.getValue(FACING) == facing;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess scheduledTickAccess, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        if (direction.getAxis().isHorizontal()) {
            // The row may have gained or lost a server: look again on the next tick
            scheduledTickAccess.scheduleTick(pos, this, 1);
            Direction facing = state.getValue(FACING);
            if (direction == facing.getClockWise()) {
                return state.setValue(JOINED_CW, joins(neighborState, facing));
            }
            if (direction == facing.getCounterClockWise()) {
                return state.setValue(JOINED_CCW, joins(neighborState, facing));
            }
        }
        return state;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        List<BlockPos> row = new ArrayList<>();
        boolean whole = row(level, pos, state.getValue(FACING), row);
        boolean network = row.stream().anyMatch(table -> Direction.Plane.HORIZONTAL.stream()
                .anyMatch(side -> level.getBlockState(table.relative(side)).is(ModBlocks.SERVER_BLOCK)));

        if (!network && !whole) {
            return; // The server may be in the part of the row that is not loaded
        }
        for (BlockPos table : row) {
            BlockState tableState = level.getBlockState(table);
            if (tableState.getValue(NETWORK) != network) {
                level.setBlock(table, tableState.setValue(NETWORK, network), Block.UPDATE_ALL);
            }
        }
    }

    /** Every server next to any table of the row of the table at {@code pos}. */
    static List<BlockPos> servers(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        TableBlock table = (TableBlock) state.getBlock();
        List<BlockPos> row = new ArrayList<>();
        table.row(level, pos, state.getValue(FACING), row);
        return row.stream()
                .flatMap(at -> Direction.Plane.HORIZONTAL.stream().map(at::relative))
                .filter(at -> level.isLoaded(at) && level.getBlockState(at).is(ModBlocks.SERVER_BLOCK))
                .toList();
    }

    /**
     * Fills {@code row} with the tables joined to the one at {@code pos}, without loading chunks. False if part of
     * the row could not be looked at.
     */
    private boolean row(Level level, BlockPos pos, Direction facing, List<BlockPos> row) {
        row.add(pos);
        boolean whole = true;
        for (Direction side : List.of(facing.getClockWise(), facing.getCounterClockWise())) {
            BlockPos next = pos.relative(side);
            for (int i = 0; i < OsLimits.MAX_ROW; i++) {
                if (!level.isLoaded(next)) {
                    whole = false;
                    break;
                }
                if (!joins(level.getBlockState(next), facing)) {
                    break;
                }
                row.add(next);
                next = next.relative(side);
            }
        }
        return whole;
    }
}
