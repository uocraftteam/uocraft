package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.item.ModDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;

import java.util.UUID;

/**
 * A block with data that survives being broken: the data goes to the {@link DiskStore} and the dropped item only
 * carries its identifier.
 */
public abstract class DataBlockEntity extends BlockEntity {
    protected UUID id = UUID.randomUUID();

    protected DataBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** The identifier its data is stored under once broken. */
    public UUID diskId() {
        return id;
    }

    /** Whether there is anything worth keeping. */
    protected abstract boolean hasData();

    /** Removes from what is saved whatever only makes sense where the block is. */
    protected abstract void forgetPlace(CompoundTag data);

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel serverLevel && hasData()) {
            CompoundTag data = saveCustomOnly(serverLevel.registryAccess());
            forgetPlace(data);
            DiskStore.of(serverLevel.getServer()).put(id, data);
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (hasData()) {
            components.set(ModDataComponents.DISK_ID.get(), id);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        UUID stored = components.get(ModDataComponents.DISK_ID.get());
        if (stored != null && level instanceof ServerLevel serverLevel) {
            // A copy of an item whose disk is already in use gets a new, empty one
            CompoundTag data = DiskStore.of(serverLevel.getServer()).take(stored);
            if (data != null) {
                loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, serverLevel.registryAccess(), data));
                setChanged();
                restored();
            }
        }
    }

    /** Called after the stored data came back. */
    protected void restored() {
    }

    /** Creative mode drops nothing, so the item with the data is dropped by hand. */
    static void keepInCreative(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && player.preventsBlockDrops()
                && level.getBlockEntity(pos) instanceof DataBlockEntity entity && entity.hasData()) {
            ItemStack stack = new ItemStack(state.getBlock());
            stack.applyComponents(entity.collectComponents());
            ItemEntity item = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
            item.setDefaultPickUpDelay();
            level.addFreshEntity(item);
        }
    }
}
