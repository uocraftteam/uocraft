package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.Nullable;

public final class ComputerBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty MOUSE = BooleanProperty.create("mouse");
    public static final BooleanProperty KEYBOARD = BooleanProperty.create("keyboard");
    public static final BooleanProperty MONITOR = BooleanProperty.create("monitor");
    public static final BooleanProperty CONNECTED_TO_SERVER = BooleanProperty.create("connected_to_server");

    /** The computer stands on a table. Once it has a monitor, see {@link #towerUnderTable}. */
    public static final BooleanProperty ON_TABLE = BooleanProperty.create("on_table");

    // All shapes are for a computer facing north
    private static final VoxelShape FLOOR_TOWER = Block.box(0, 0, 4, 3, 10, 13);
    private static final VoxelShape FLOOR_MONITOR = Block.box(4, 0, 11, 16, 11, 15);
    private static final VoxelShape FLOOR_KEYBOARD = Block.box(6, 0, 3, 14, 1, 7);
    private static final VoxelShape FLOOR_MOUSE = Block.box(3.5, 0, 4, 5.5, 1.5, 6.5);
    private static final VoxelShape TABLE_MONITOR = Block.box(2, 0, 11, 14, 11, 15);
    private static final VoxelShape TABLE_KEYBOARD = Block.box(5, 0, 3, 13, 1, 7);
    private static final VoxelShape TABLE_MOUSE = Block.box(2, 0, 4, 4, 1.5, 6.5);

    public ComputerBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(getStateDefinition().any()
                .setValue(FACING, Direction.NORTH)
                .setValue(MOUSE, false)
                .setValue(KEYBOARD, false)
                .setValue(MONITOR, false)
                .setValue(CONNECTED_TO_SERVER, false)
                .setValue(ON_TABLE, false)
        );
    }


    /** With the three accessories, the computer can be used. */
    public static boolean isComplete(BlockState state) {
        return state.getValue(MOUSE) && state.getValue(KEYBOARD) && state.getValue(MONITOR);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ComputerBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || type != ModBlockEntities.COMPUTER_BLOCK_ENTITY.get()) {
            return null;
        }
        return (tickLevel, pos, tickState, entity) -> ((ComputerBlockEntity) entity).serverTick();
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    /** {@code direction} points from whoever asks towards the computer. */
    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof ComputerBlockEntity computer
                ? computer.redstoneOutput(direction.getOpposite().get3DDataValue())
                : 0;
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return getSignal(state, level, pos, direction);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING).add(MOUSE).add(KEYBOARD).add(MONITOR).add(CONNECTED_TO_SERVER).add(ON_TABLE);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {

        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();

        return this.defaultBlockState()
                .setValue(FACING, facing)
                .setValue(MOUSE, false)
                .setValue(KEYBOARD, false)
                .setValue(MONITOR, false)
                .setValue(ON_TABLE, level.getBlockState(pos.below()).getBlock() instanceof TableBlock)
                .setValue(CONNECTED_TO_SERVER, hasNetwork(level, pos, facing));
    }

    /**
     * The tower only goes under the table when the monitor takes its place: without one it stays on top,
     * so that the computer can still be seen and clicked.
     */
    private static boolean towerUnderTable(BlockState state) {
        return state.getValue(ON_TABLE) && state.getValue(MONITOR);
    }

    @Override
    protected @NotNull VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean desk = towerUnderTable(state);
        VoxelShape shape = desk ? TABLE_MONITOR : FLOOR_TOWER;
        if (!desk && state.getValue(MONITOR)) {
            shape = Shapes.or(shape, FLOOR_MONITOR);
        }
        if (state.getValue(KEYBOARD)) {
            shape = Shapes.or(shape, desk ? TABLE_KEYBOARD : FLOOR_KEYBOARD);
        }
        if (state.getValue(MOUSE)) {
            shape = Shapes.or(shape, desk ? TABLE_MOUSE : FLOOR_MOUSE);
        }
        return Shapes.rotateHorizontal(shape).get(state.getValue(FACING));
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.isEmpty()) {
            return InteractionResult.TRY_WITH_EMPTY_HAND; // Goes on to useWithoutItem, which opens or removes accessories
        }
        if (stack.is(ModItems.NETWORK_CARD.get())) {
            return InteractionResult.PASS; // The card does its own thing
        }
        if (isComplete(state)) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }

        BooleanProperty accessory = stack.is(ModItems.KEYBOARD.get()) ? KEYBOARD
                : stack.is(ModItems.MOUSE.get()) ? MOUSE
                : stack.is(ModItems.MONITOR.get()) ? MONITOR
                : null;
        if (accessory == null || state.getValue(accessory)) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide()) {
            level.setBlock(pos, state.setValue(accessory, true), Block.UPDATE_ALL);
            stack.consume(1, player);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        boolean emptyHanded = player.getMainHandItem().isEmpty();
        if (isComplete(state) && !(player.isSecondaryUseActive() && emptyHanded)) {
            if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof ComputerBlockEntity computer
                    && !serverPlayer.isSpectator()) {
                computer.open(serverPlayer);
            }
            return InteractionResult.SUCCESS;
        }
        if (!emptyHanded) {
            return InteractionResult.PASS; // Only an empty hand takes accessories out
        }
        BooleanProperty accessory = state.getValue(MOUSE) ? MOUSE
                : state.getValue(KEYBOARD) ? KEYBOARD
                : state.getValue(MONITOR) ? MONITOR
                : null;
        if (accessory == null) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide()) {
            Item item = accessory == MOUSE ? ModItems.MOUSE.get()
                    : accessory == KEYBOARD ? ModItems.KEYBOARD.get()
                    : ModItems.MONITOR.get();
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(item));
            level.setBlock(pos, state.setValue(accessory, false), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        // Whatever was powered by the computer has to notice
        for (Direction direction : Direction.values()) {
            level.updateNeighborsAt(pos.relative(direction), this);
        }
        level.updateNeighborsAt(pos, this);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        DataBlockEntity.keepInCreative(level, pos, state, player);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void playerDestroy(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, ItemStack tool) {
        dropAccessories(level, pos, state);
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
    }

    private static void dropAccessories(Level level, BlockPos pos, BlockState state) {
        if (state.getValue(KEYBOARD)) {
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(ModItems.KEYBOARD.get()));
        }
        if (state.getValue(MOUSE)) {
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(ModItems.MOUSE.get()));
        }
        if (state.getValue(MONITOR)) {
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(ModItems.MONITOR.get()));
        }
    }

    /** A server right behind gives network, and so does a table below that has it. */
    private static boolean hasNetwork(LevelReader level, BlockPos pos, Direction facing) {
        BlockState below = level.getBlockState(pos.below());
        return level.getBlockState(pos.relative(facing.getOpposite())).is(ModBlocks.SERVER_BLOCK)
                || below.getBlock() instanceof TableBlock && below.getValue(TableBlock.NETWORK);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess scheduledTickAccess, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        boolean tableBelow = level.getBlockState(pos.below()).getBlock() instanceof TableBlock;
        if (state.getValue(ON_TABLE) && !tableBelow) {
            scheduledTickAccess.scheduleTick(pos, this, 1); // The table is gone: fall off
        }
        // The block entity joins or leaves the network on the next tick
        scheduledTickAccess.scheduleTick(pos, this, 1);
        boolean linked = level.getBlockEntity(pos) instanceof ComputerBlockEntity computer && computer.hasLink();
        return state
                .setValue(ON_TABLE, state.getValue(ON_TABLE) || tableBelow)
                .setValue(CONNECTED_TO_SERVER, linked || hasNetwork(level, pos, state.getValue(FACING)));
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(ON_TABLE) && !(level.getBlockState(pos.below()).getBlock() instanceof TableBlock)) {
            dropAccessories(level, pos, state);
            level.destroyBlock(pos, true);
        } else if (level.getBlockEntity(pos) instanceof ComputerBlockEntity computer) {
            computer.refreshNetwork();
        }
    }

}
