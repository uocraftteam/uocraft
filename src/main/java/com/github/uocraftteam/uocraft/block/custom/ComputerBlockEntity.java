package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.computer.DiskShelf;
import com.github.uocraftteam.uocraft.computer.FsException;
import com.github.uocraftteam.uocraft.computer.ModDataComponents;
import com.github.uocraftteam.uocraft.computer.VirtualFileSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** A computer as a machine of its own: its disk, its name and who placed it. Nothing of this is sent to clients. */
public final class ComputerBlockEntity extends BlockEntity {
    public static final String HOSTNAME_FILE = "/etc/hostname";
    public static final String SSHD_CONFIG = "/etc/ssh/sshd_config";
    public static final String AUTHORIZED_PLAYERS = "/etc/ssh/authorized_players";
    public static final String WEB_ROOT = "/var/www";
    private static final List<String> RESERVED_NAMES = List.of("gateway", "server", "localhost");

    private UUID diskId = UUID.randomUUID();
    private VirtualFileSystem disk;
    /** Whether the disk has anything worth keeping when the computer becomes an item. */
    private boolean modified;
    private @Nullable UUID owner;
    private String ownerName = "";
    /** The server that last gave this computer an address. */
    private @Nullable BlockPos leaseServer;

    public ComputerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.COMPUTER_BLOCK_ENTITY.get(), pos, state);
        this.disk = freshDisk();
    }

    private VirtualFileSystem freshDisk() {
        VirtualFileSystem fresh = new VirtualFileSystem();
        try {
            for (String directory : List.of(VirtualFileSystem.HOME, "/etc/ssh", WEB_ROOT, "/tmp")) {
                fresh.mkdir(directory, true);
            }
            fresh.write(HOSTNAME_FILE, defaultHostname() + "\n", false);
            fresh.write(SSHD_CONFIG, "enabled yes\n", false);
            fresh.write(AUTHORIZED_PLAYERS, "", false);
            fresh.write(VirtualFileSystem.HOME + "/readme.txt",
                    "Type 'help' to see the commands.\nWrite " + WEB_ROOT + "/index.html to publish a page.\n", false);
        } catch (FsException e) {
            throw new IllegalStateException("The initial disk does not fit", e);
        }
        return fresh;
    }

    public VirtualFileSystem disk() {
        return disk;
    }

    public UUID diskId() {
        return diskId;
    }

    /** Gives a computer a new identity, for copies made in creative mode. */
    public void newDiskId() {
        diskId = UUID.randomUUID();
        setChanged();
    }

    public void diskChanged() {
        modified = true;
        setChanged();
    }

    public boolean hasData() {
        return modified;
    }

    public @Nullable UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public void setOwner(Player player) {
        owner = player.getUUID();
        ownerName = player.getGameProfile().name();
        setChanged();
    }

    private String defaultHostname() {
        return "pc-" + diskId.toString().substring(0, 4);
    }

    public static boolean isValidHostname(String name) {
        return name.matches("[a-z][a-z0-9-]{0,15}") && !RESERVED_NAMES.contains(name);
    }

    public String hostname() {
        String name = firstLine(HOSTNAME_FILE).toLowerCase(Locale.ROOT);
        return isValidHostname(name) ? name : defaultHostname();
    }

    private String firstLine(String path) {
        try {
            return disk.read(path).lines().findFirst().orElse("").strip();
        } catch (FsException e) {
            return "";
        }
    }

    public boolean sshEnabled() {
        return firstLine(SSHD_CONFIG).equals("enabled yes");
    }

    /** Whether a player may log in from another computer. The one who placed it always may, while sshd is on. */
    public boolean allowsSsh(Player player) {
        if (!sshEnabled()) {
            return false;
        }
        if (player.getUUID().equals(owner)) {
            return true;
        }
        try {
            String name = player.getGameProfile().name();
            return Arrays.stream(disk.read(AUTHORIZED_PLAYERS).split("\n")).anyMatch(line -> line.strip().equalsIgnoreCase(name));
        } catch (FsException e) {
            return false;
        }
    }

    public @Nullable BlockPos leaseServer() {
        return leaseServer;
    }

    public void setLeaseServer(BlockPos pos) {
        if (!pos.equals(leaseServer)) {
            leaseServer = pos.immutable();
            setChanged();
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("disk_id", UUIDUtil.CODEC, diskId);
        output.store("disk", VirtualFileSystem.CODEC, disk);
        output.putBoolean("modified", modified);
        output.storeNullable("owner", UUIDUtil.CODEC, owner);
        output.putString("owner_name", ownerName);
        output.storeNullable("lease_server", BlockPos.CODEC, leaseServer);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        diskId = input.read("disk_id", UUIDUtil.CODEC).orElse(diskId);
        disk = input.read("disk", VirtualFileSystem.CODEC).orElseGet(this::freshDisk);
        modified = input.getBooleanOr("modified", false);
        owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
        ownerName = input.getStringOr("owner_name", "");
        leaseServer = input.read("lease_server", BlockPos.CODEC).orElse(null);
    }

    /** A creative copy of a computer with its data would send the whole disk to the client: leave everything out. */
    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(ValueOutput output) {
        for (String key : List.of("disk_id", "disk", "modified", "owner", "owner_name", "lease_server")) {
            output.discard(key);
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (modified) {
            components.set(ModDataComponents.DISK_ID.get(), diskId);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        UUID id = components.get(ModDataComponents.DISK_ID.get());
        if (id != null && level instanceof ServerLevel serverLevel) {
            VirtualFileSystem shelved = DiskShelf.get(serverLevel.getServer()).take(id);
            if (shelved != null) {
                diskId = id;
                disk = shelved;
                diskChanged();
            }
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel serverLevel) {
            if (modified) {
                DiskShelf.get(serverLevel.getServer()).put(diskId, disk);
            }
            if (leaseServer != null && serverLevel.hasChunkAt(leaseServer)
                    && serverLevel.getBlockEntity(leaseServer) instanceof ServerBlockEntity server) {
                server.release(diskId);
            }
        }
    }
}
