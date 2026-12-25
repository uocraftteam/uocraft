package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

public final class CoffeeMachineBlock extends Block {
    public static final int MAX_COFFEES = 5;

    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    /** Shared by the whole machine: only the value on the upper half counts, the lower half stays at 0. */
    public static final IntegerProperty COFFEES_REMAINING = IntegerProperty.create("coffees_remaining", 0, MAX_COFFEES);

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF, COFFEES_REMAINING);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction direction = context.getHorizontalDirection().getOpposite();

        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();

        if (pos.getY() < level.getMaxY() - 1 && level.getBlockState(pos.above()).canBeReplaced()) {
            return this.defaultBlockState().setValue(FACING, direction);
        } else {
            return null;
        }

    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        level.setBlockAndUpdate(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER).setValue(COFFEES_REMAINING, MAX_COFFEES));
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && (player.isCreative() || !player.hasCorrectToolForDrops(state, level, pos))) {
            preventDropFromBottomPart(level, pos, state, player);
        }

        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess scheduledTickAccess, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        DoubleBlockHalf half = state.getValue(HALF);

        if (direction.getAxis() == Direction.Axis.Y && (half == DoubleBlockHalf.LOWER) == (direction == Direction.UP)) {
            if (neighborState.is(this) && neighborState.getValue(HALF) != half) {
                return super.updateShape(state, level, scheduledTickAccess, pos, direction, neighborPos, neighborState, random);
            }
            return Blocks.AIR.defaultBlockState();
        }

        if (half == DoubleBlockHalf.LOWER && direction == Direction.DOWN && !state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }

        return super.updateShape(state, level, scheduledTickAccess, pos, direction, neighborPos, neighborState, random);
    }

    public CoffeeMachineBlock(Block.Properties properties) {
        super(properties);
        this.registerDefaultState(getStateDefinition().any()
                .setValue(FACING, Direction.NORTH)
                .setValue(HALF, DoubleBlockHalf.LOWER)
                .setValue(COFFEES_REMAINING, 0));
    }

    protected static void preventDropFromBottomPart(Level level, BlockPos pos, BlockState state, Player player) {
        DoubleBlockHalf doubleblockhalf = (DoubleBlockHalf) state.getValue(HALF);
        if (doubleblockhalf == DoubleBlockHalf.UPPER) {
            BlockPos blockpos = pos.below();
            BlockState blockstate = level.getBlockState(blockpos);
            if (blockstate.is(state.getBlock()) && blockstate.getValue(HALF) == DoubleBlockHalf.LOWER) {
                BlockState blockstate1 = blockstate.getFluidState().is(Fluids.WATER) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
                level.setBlock(blockpos, blockstate1, 35);
                level.levelEvent(player, 2001, blockpos, Block.getId(blockstate));
            }
        }
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.is(Items.COCOA_BEANS)) {
            return refill(stack, state, level, pos, player);
        }
        return dispenseCoffee(state, level, pos);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        return dispenseCoffee(state, level, pos);
    }

    private static BlockPos getUpperPos(BlockState state, BlockPos pos) {
        return state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos : pos.above();
    }

    /** One item fills the machine completely. */
    private InteractionResult refill(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player) {
        BlockPos upperPos = getUpperPos(state, pos);
        BlockState upperState = level.getBlockState(upperPos);

        if (!upperState.is(this)) {
            return InteractionResult.PASS;
        }
        if (upperState.getValue(COFFEES_REMAINING) == MAX_COFFEES) {
            // Not PASS: the click would go on to the other hand and dispense a coffee
            return InteractionResult.CONSUME;
        }

        if (!level.isClientSide()) {
            level.setBlock(upperPos, upperState.setValue(COFFEES_REMAINING, MAX_COFFEES), Block.UPDATE_ALL);
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.COMPOSTER_FILL_SUCCESS, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    private InteractionResult dispenseCoffee(BlockState state, Level level, BlockPos pos) {
        BlockPos upperPos = getUpperPos(state, pos);
        BlockState upperState = level.getBlockState(upperPos);
        int coffeesRemaining = upperState.is(this) ? upperState.getValue(COFFEES_REMAINING) : 0;

        if (coffeesRemaining == 0) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide()) {
            level.setBlock(upperPos, upperState.setValue(COFFEES_REMAINING, coffeesRemaining - 1), Block.UPDATE_ALL);
            BlockPos coffeeDropPos = pos.relative(state.getValue(FACING));
            Containers.dropItemStack(level,
                    coffeeDropPos.getX(),
                    coffeeDropPos.getY(),
                    coffeeDropPos.getZ(),
                    new ItemStack(ModItems.COFFEE.get())
            );
        }
        return InteractionResult.SUCCESS;
    }
}
