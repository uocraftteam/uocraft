package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.os.DiskData;
import com.github.uocraftteam.uocraft.os.DiskStore;
import com.github.uocraftteam.uocraft.os.OsException;
import com.github.uocraftteam.uocraft.os.ServerSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * Which disk of the {@link DiskStore} the computers wired to this server share. A server gets one the first time
 * someone logs into it; until then there is nothing to keep but who administers it.
 */
public final class ServerBlockEntity extends BlockEntity {
    private static final String DISK_ID = "disk_id";
    private static final String ADMIN = "admin";
    /** Where the first version saved the whole disk. */
    private static final String LEGACY_DISK = "disk";

    private @Nullable UUID disk;
    private @Nullable UUID admin;
    /** A disk of the first version, still to be moved into the store. */
    private @Nullable DiskData legacy;
    /** The system while it is not in the store. */
    private @Nullable ServerSystem unsaved;

    public ServerBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.SERVER_BLOCK_ENTITY.get(), pos, blockState);
    }

    private DiskStore store() {
        return DiskStore.of(((ServerLevel) level).getServer());
    }

    /** Only on the server side. */
    public ServerSystem system() {
        if (legacy != null) {
            if (unsaved == null) {
                unsaved = ServerSystem.load(legacy);
            }
            UUID id = store().add(unsaved);
            if (id == null) {
                return unsaved;
            }
            disk = id;
            legacy = null;
            unsaved = null;
            setChanged();
        }
        if (disk != null) {
            ServerSystem system = store().get(disk);
            if (system == null) {
                // The disk was lost outside the game, such as by copying the block to another world
                system = new ServerSystem();
                if (admin != null) {
                    system.claim(admin);
                }
                store().put(disk, system);
            }
            return system;
        }
        if (unsaved == null) {
            unsaved = new ServerSystem();
            if (admin != null) {
                unsaved.claim(admin);
            }
        }
        return unsaved;
    }

    /** The system, giving it a place in the store to be saved in. */
    public ServerSystem mount() throws OsException {
        ServerSystem system = system();
        if (disk == null) {
            UUID id = store().add(system);
            if (id == null) {
                throw new OsException("The world has no room for more server disks");
            }
            disk = id;
            legacy = null;
            unsaved = null;
            setChanged();
        }
        return system;
    }

    /** Call after changing the system. */
    public void changed() {
        if (disk != null) {
            store().setDirty();
        }
        setChanged();
    }

    /** The first one to claim a server administers it. */
    public void claim(UUID player) {
        if (disk != null || legacy != null) {
            system().claim(player);
            changed();
        } else if (admin == null) {
            admin = player;
            unsaved = null;
            setChanged();
        }
    }

    /** Whether there is anything worth keeping. */
    public boolean hasData() {
        return disk != null || legacy != null;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.storeNullable(DISK_ID, UUIDUtil.STRING_CODEC, disk);
        output.storeNullable(ADMIN, UUIDUtil.STRING_CODEC, admin);
        output.storeNullable(LEGACY_DISK, DiskData.CODEC, legacy);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        disk = input.read(DISK_ID, UUIDUtil.STRING_CODEC).orElse(null);
        admin = input.read(ADMIN, UUIDUtil.STRING_CODEC).orElse(null);
        legacy = input.read(LEGACY_DISK, DiskData.CODEC).orElse(null);
        unsaved = null;
    }

    // Only the id of the disk travels with the item of the server

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (disk != null || admin != null) {
            components.set(ModDataComponents.SERVER_ID.get(),
                    new ServerId(Optional.ofNullable(disk), Optional.ofNullable(admin)));
        }
        if (legacy != null) {
            components.set(ModDataComponents.DISK.get(), legacy);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        ServerId id = components.get(ModDataComponents.SERVER_ID.get());
        if (id != null) {
            disk = id.disk().orElse(null);
            admin = id.admin().orElse(null);
            unsaved = null;
        }
        DiskData old = components.get(ModDataComponents.DISK.get());
        if (old != null) {
            legacy = old;
            unsaved = null;
        }
    }

    @Override
    public void removeComponentsFromTag(ValueOutput output) {
        output.discard(DISK_ID);
        output.discard(ADMIN);
        output.discard(LEGACY_DISK);
    }
}
