package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.computer.ComputerServer;
import com.github.uocraftteam.uocraft.computer.ComputerState;
import com.github.uocraftteam.uocraft.computer.DiskShelf;
import com.github.uocraftteam.uocraft.computer.FsException;
import com.github.uocraftteam.uocraft.computer.Lan;
import com.github.uocraftteam.uocraft.computer.Limits;
import com.github.uocraftteam.uocraft.computer.Machine;
import com.github.uocraftteam.uocraft.computer.ModDataComponents;
import com.github.uocraftteam.uocraft.computer.User;
import com.github.uocraftteam.uocraft.computer.VirtualFileSystem;
import com.github.uocraftteam.uocraft.computer.kernel.Kernel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * A computer as a machine of its own: its disk, its name, who placed it and what it is running. Processes are not saved:
 * they start again from {@code /etc/rc.local}. Clients only get what {@link ComputerState} has.
 */
public final class ComputerBlockEntity extends BlockEntity implements Machine {
    public static final String HOSTNAME_FILE = "/etc/hostname";
    public static final String SSHD_CONFIG = "/etc/ssh/sshd_config";
    public static final String AUTHORIZED_PLAYERS = "/etc/ssh/authorized_players";
    public static final String WEB_ROOT = "/var/www";
    private static final int SIDES = 6;
    /** Ticks between two messages to other players, so that a script cannot flood them. */
    private static final int NOTICE_PERIOD = 10;
    private static final List<String> RESERVED_NAMES = List.of("gateway", "server", "localhost", "all");

    private UUID diskId = UUID.randomUUID();
    private VirtualFileSystem disk;
    /** Whether the disk has anything worth keeping when the computer becomes an item. */
    private boolean modified;
    private @Nullable UUID owner;
    private String ownerName = "";
    /** The server that last gave this computer an address. */
    private @Nullable BlockPos leaseServer;

    private final Kernel kernel = new Kernel(this);
    private boolean booted;
    private long ticked = -1;
    private final int[] redstone = new int[SIDES];
    private final long[] redstoneChanged = new long[SIDES];
    /** Messages for the programs, by port. */
    private final Map<Integer, Deque<Message>> inbox = new HashMap<>();
    /** When the next message to other players can be sent from here. */
    private long nextNotice;

    /** The players with the screen open. */
    private final Map<UUID, ServerPlayer> watchers = new LinkedHashMap<>();
    private long sentRevision = -1;

    public ComputerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.COMPUTER_BLOCK_ENTITY.get(), pos, state);
        this.disk = freshDisk();
        Arrays.fill(redstoneChanged, -1);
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
            fresh.write("/etc/rc.local", "#!/bin/sh\n# Commands written here run when the computer starts.\n", false);
            fresh.write(VirtualFileSystem.HOME + "/readme.txt",
                    "Type 'help' to see the commands.\nWrite " + WEB_ROOT + "/index.html to publish a page.\n", false);
        } catch (FsException e) {
            throw new IllegalStateException("The initial disk does not fit", e);
        }
        return fresh;
    }

    @Override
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

    @Override
    public void diskChanged() {
        modified = true;
        setChanged();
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

    @Override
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
    public boolean allowsSsh(User user) {
        if (!sshEnabled()) {
            return false;
        }
        if (user.id() == null) {
            return false; // The system of a computer that nobody placed is nobody
        }
        if (user.id().equals(owner)) {
            return true;
        }
        try {
            String name = user.name();
            return Arrays.stream(disk.read(AUTHORIZED_PLAYERS).split("\n")).anyMatch(line -> line.strip().equalsIgnoreCase(name));
        } catch (FsException e) {
            return false;
        }
    }

    public boolean hasWeb() {
        return disk.isFile(WEB_ROOT + "/index.html");
    }

    /** The network as it is now. */
    public Lan lan() {
        return Lan.from((ServerLevel) level, this);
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

    // Processes

    public Kernel kernel() {
        return kernel;
    }

    /** Advances the processes. It does nothing the second time in the same tick. */
    public void serverTick() {
        if (ticked == time() || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ticked = time();
        boot();
        if (!kernel.idle()) {
            TickBudget.spend(kernel.run(TickBudget.share(serverLevel)));
        }
        sync();
    }

    /** Runs the startup script once after the computer is loaded or placed. */
    public void boot() {
        if (!booted) {
            booted = true;
            kernel.boot();
        }
    }

    // What the processes see

    @Override
    public long time() {
        return level == null ? 0 : level.getGameTime();
    }

    @Override
    public String date() {
        long clock = level == null ? 0 : level.getOverworldClockTime();
        // Day time starts at six in the morning
        long minutes = (clock + 6000) % 24000 * 60 / 1000;
        return String.format(Locale.ROOT, "Day %d %02d:%02d", (clock + 6000) / 24000 + 1, minutes / 60, minutes % 60);
    }

    /** The owner is root. A computer nobody placed (by command) is managed by whoever sits at it. */
    @Override
    public boolean isAdmin(User user) {
        return owner == null ? !user.remote() : owner.equals(user.id());
    }

    @Override
    public User systemUser() {
        return owner == null ? User.ROOT : new User(owner, ownerName, false);
    }

    @Override
    public boolean isWatching(User user) {
        return watchers().stream().anyMatch(player -> player.getUUID().equals(user.id()));
    }

    @Override
    public boolean online() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition)
                && getBlockState().getValue(ComputerBlock.CONNECTED_TO_SERVER);
    }

    /** Leaves a message for whatever program reads that port. @return false if it does not fit */
    public boolean deliver(int port, Message message) {
        Deque<Message> queue = inbox.get(port);
        if (queue == null) {
            if (inbox.size() >= Limits.MAX_PORTS) {
                return false;
            }
            queue = new ArrayDeque<>();
            inbox.put(port, queue);
        }
        return queue.size() < Limits.MAX_QUEUE && queue.add(message);
    }

    @Override
    public @Nullable Message receive(int port) {
        Deque<Message> queue = inbox.get(port);
        if (queue == null) {
            return null;
        }
        Message message = queue.poll();
        if (queue.isEmpty()) {
            inbox.remove(port);
        }
        return message;
    }

    /** Sides are named as seen by whoever sits in front of the screen, or by compass. */
    @Override
    public int side(String name) {
        Direction facing = getBlockState().getValue(ComputerBlock.FACING);
        Direction direction = switch (name) {
            case "front" -> facing;
            case "back" -> facing.getOpposite();
            case "left" -> facing.getClockWise();
            case "right" -> facing.getCounterClockWise();
            case "top", "up" -> Direction.UP;
            case "bottom", "down" -> Direction.DOWN;
            case "north" -> Direction.NORTH;
            case "south" -> Direction.SOUTH;
            case "east" -> Direction.EAST;
            case "west" -> Direction.WEST;
            default -> null;
        };
        return direction == null ? -1 : direction.get3DDataValue();
    }

    @Override
    public int redstoneInput(int side) {
        if (level == null) {
            return 0;
        }
        Direction direction = Direction.from3DDataValue(side);
        BlockPos neighbor = worldPosition.relative(direction);
        return level.isLoaded(neighbor) ? level.getSignal(neighbor, direction) : 0;
    }

    @Override
    public int redstoneOutput(int side) {
        return redstone[side];
    }

    @Override
    public boolean setRedstone(int side, int power) {
        if (level == null || redstone[side] == power) {
            return true;
        }
        // One change per side and tick, so that a loop cannot flood the world with updates
        if (redstoneChanged[side] == level.getGameTime()) {
            return false;
        }
        redstoneChanged[side] = level.getGameTime();
        redstone[side] = power;
        setChanged();
        Block block = getBlockState().getBlock();
        BlockPos neighbor = worldPosition.relative(Direction.from3DDataValue(side));
        level.updateNeighborsAt(worldPosition, block);
        if (level.isLoaded(neighbor)) {
            level.updateNeighborsAt(neighbor, block);
        }
        return true;
    }

    // Players looking at the screen

    /** The players using this computer right now. */
    public Collection<ServerPlayer> watchers() {
        watchers.values().removeIf(player -> player.hasDisconnected() || ComputerServer.usable(player, worldPosition) != this);
        return List.copyOf(watchers.values());
    }

    public void watch(ServerPlayer player) {
        boot();
        watchers.put(player.getUUID(), player);
        joinServer(lan());
    }

    public void stopWatching(ServerPlayer player) {
        watchers.remove(player.getUUID());
    }

    private void joinServer(Lan lan) {
        ServerBlockEntity server = lan.server();
        if (server != null) {
            watchers.values().forEach(player -> server.mailboxes().join(User.of(player)));
        }
    }

    /** Whether a message to other players can be sent from here now. */
    public boolean canNotify() {
        return time() >= nextNotice;
    }

    /** The same, but from now on the next one has to wait. */
    public boolean mayNotify() {
        if (!canNotify()) {
            return false;
        }
        nextNotice = time() + NOTICE_PERIOD;
        return true;
    }

    /** Shows a message to a player who is using this computer. */
    public void notify(ServerPlayer player, String kind, String from, String text) {
        ComputerServer.send(player, ComputerServer.notice(this, kind, from, text));
    }

    /** Sends the screens to the players when something changes. */
    private void sync() {
        if (watchers.isEmpty()) {
            return;
        }
        // At most every other tick; once a second the network is looked at again
        boolean periodic = time() % 20 == 0;
        if (time() % 2 != 0 || !periodic && kernel.revision() == sentRevision) {
            return;
        }
        sentRevision = kernel.revision();
        Collection<ServerPlayer> players = watchers();
        if (players.isEmpty()) {
            return;
        }
        Lan lan = lan();
        joinServer(lan);
        players.forEach(player -> ComputerServer.send(player, ComputerState.of(this, lan, User.of(player))));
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
        output.putIntArray("redstone", redstone.clone());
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
        input.getIntArray("redstone").ifPresent(saved -> System.arraycopy(saved, 0, redstone, 0, Math.min(saved.length, SIDES)));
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
        kernel.processes().forEach(process -> kernel.kill(process, 137));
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
