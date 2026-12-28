package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.os.DiskData;
import com.github.uocraftteam.uocraft.os.ServerSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Holds the system that every computer wired to this server shares. */
public final class ServerBlockEntity extends BlockEntity {
    private static final String DISK = "disk";

    private ServerSystem system = new ServerSystem();

    public ServerBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.SERVER_BLOCK_ENTITY.get(), pos, blockState);
    }

    public ServerSystem system() {
        return system;
    }

    /** Whether there is anything worth keeping. */
    public boolean hasData() {
        return !system.userNames().isEmpty();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store(DISK, DiskData.CODEC, system.save());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        system = input.read(DISK, DiskData.CODEC).map(ServerSystem::load).orElseGet(ServerSystem::new);
    }

    // The disk travels with the item of the server

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (hasData()) {
            components.set(ModDataComponents.DISK.get(), system.save());
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        DiskData disk = components.get(ModDataComponents.DISK.get());
        if (disk != null) {
            system = ServerSystem.load(disk);
        }
    }

    @Override
    public void removeComponentsFromTag(ValueOutput output) {
        output.discard(DISK);
    }
}
