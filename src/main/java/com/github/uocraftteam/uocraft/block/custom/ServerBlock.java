package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.computer.NetworkGraph;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public final class ServerBlock extends Block implements EntityBlock {
    public ServerBlock(Properties p) {
        super(p);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos blockPos, BlockState blockState) {
        return new ServerBlockEntity(blockPos, blockState);
    }

    /** In creative nothing drops, but a server with addresses gives its item so that they are not lost. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && player.isCreative()
                && level.getBlockEntity(pos) instanceof ServerBlockEntity server && server.hasData()) {
            ItemStack stack = new ItemStack(this);
            stack.applyComponents(server.collectComponents());
            popResource(level, pos, stack);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        level.updateNeighborsAt(pos, state.getBlock());

        super.onPlace(state, level, pos, oldState, movedByPiston);
        level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        NetworkGraph.refresh(level, pos);
    }
}
