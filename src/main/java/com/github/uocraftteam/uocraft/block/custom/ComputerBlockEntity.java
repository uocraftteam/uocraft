package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.network.ComputerStatePayload;
import com.github.uocraftteam.uocraft.os.Host;
import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.kernel.Kernel;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The inside of a computer: its disk and processes, and how they reach the network and redstone.
 * Disk, name, network link and redstone outputs are saved; processes start again from {@code /etc/rc.local}.
 */
public final class ComputerBlockEntity extends DataBlockEntity implements Host {
    private static final int SIDES = 6;
    /** Requests a computer accepts from players in one tick. */
    private static final int MAX_ACTIONS_PER_TICK = 20;

    private String hostname = "pc-" + id.toString().substring(0, 4);
    private final String defaultHostname = hostname;
    /** The server chosen with a network card. */
    private @Nullable BlockPos link;
    /** The server whose network we are a member of. */
    private @Nullable BlockPos joined;
    /** Programs may ask about the network many times in a tick, so the server is looked for once. */
    private long lookedAt = -1;
    private @Nullable BlockPos lookedUp;
    private final FileSystem files = new FileSystem();
    private final List<String> history = new ArrayList<>();
    private final Kernel kernel = new Kernel(this, files, history);
    private final int[] redstone = new int[SIDES];
    private final long[] redstoneChanged = new long[SIDES];
    private boolean booted;

    private final Set<ServerPlayer> watchers = new LinkedHashSet<>();
    private record Sent(int generation, long written) {
    }

    private long sentRevision = -1;
    private final Map<Integer, Sent> sent = new HashMap<>();
    private @Nullable ComputerStatePayload lastSent;
    private long beeped = -Limits.BEEP_INTERVAL;
    private long actionTick = -1;
    private int actions;

    public ComputerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.COMPUTER_BLOCK_ENTITY.get(), pos, state);
        files.onChange(this::setChanged);
        Arrays.fill(redstoneChanged, -1);
    }

    public Kernel kernel() {
        return kernel;
    }

    public void serverTick() {
        boot();
        kernel.cron();
        if (!kernel.idle() && level instanceof ServerLevel serverLevel) {
            TickBudget.spend(kernel.run(TickBudget.share(serverLevel)));
        }
        sync();
    }

    /** Runs once after being loaded or placed. */
    public void boot() {
        if (!booted) {
            booted = true;
            refreshNetwork();
            kernel.boot();
        }
    }

    // Network

    private @Nullable ServerBlockEntity serverAt(BlockPos pos) {
        return level != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ServerBlockEntity server
                ? server : null;
    }

    /**
     * Where the server is: the one of the network card wins over one right behind, which wins over one next to
     * the table. Null if there is none, or if the linked one is in a chunk that is not loaded.
     */
    private @Nullable BlockPos findServer() {
        if (level == null) {
            return null;
        }
        if (link != null) {
            if (!level.isLoaded(link)) {
                return null;
            }
            if (serverAt(link) != null) {
                return link;
            }
            link = null; // The server is gone
            setChanged();
        }
        BlockPos behind = worldPosition.relative(getBlockState().getValue(ComputerBlock.FACING).getOpposite());
        if (serverAt(behind) != null) {
            return behind;
        }
        return TableBlock.findServer(level, worldPosition.below());
    }

    /** @return the server, after joining its network, or null if there is no network */
    private @Nullable ServerBlockEntity network() {
        if (lookedAt != time()) {
            lookedAt = time();
            lookedUp = findServer();
        }
        BlockPos found = lookedUp;
        if (joined != null && !joined.equals(found) && !(link != null && found == null)) {
            ServerBlockEntity old = serverAt(joined);
            if (old != null) {
                old.leave(id);
            }
            joined = null;
            setChanged();
        }
        ServerBlockEntity server = found == null ? null : serverAt(found);
        if (server == null) {
            return null;
        }
        String name = server.join(id, worldPosition, hostname);
        if (name == null) {
            return null;
        }
        if (!found.equals(joined) || !name.equals(hostname)) {
            joined = found.immutable();
            hostname = name;
            setChanged();
            kernel.changed();
        }
        return server;
    }

    /** Joins or leaves networks and updates the screen of the block. Called when something around changes. */
    public void refreshNetwork() {
        if (level == null || level.isClientSide()) {
            return;
        }
        lookedAt = -1;
        ServerBlockEntity server = network();
        BlockState state = level.getBlockState(worldPosition);
        // A linked server that is not loaded cannot be checked: the screen stays as it was
        boolean unknown = link != null && !level.isLoaded(link);
        if (state.getBlock() instanceof ComputerBlock && !unknown
                && state.getValue(ComputerBlock.CONNECTED_TO_SERVER) != (server != null)) {
            level.setBlock(worldPosition, state.setValue(ComputerBlock.CONNECTED_TO_SERVER, server != null), Block.UPDATE_ALL);
        }
        kernel.changed();
    }

    public boolean isJoined(UUID member, BlockPos server) {
        return id.equals(member) && server.equals(joined);
    }

    public boolean hasLink() {
        return link != null;
    }

    public @Nullable BlockPos link() {
        return link;
    }

    /** Sets or forgets the server chosen with a network card. */
    public void setLink(@Nullable BlockPos server) {
        link = server == null ? null : server.immutable();
        setChanged();
        refreshNetwork();
    }

    void serverRemoved(BlockPos server) {
        if (server.equals(link)) {
            link = null;
        }
        if (server.equals(joined)) {
            joined = null;
        }
        setChanged();
        lookedAt = -1;
        if (level != null) {
            // Looked at on the next tick, once the server is completely gone
            level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    // Programs of the server

    @Override
    public @Nullable List<Package> packages() {
        ServerBlockEntity server = network();
        return server == null ? null : server.packages(id);
    }

    @Override
    public @Nullable String publish(String name, String description, String script) {
        ServerBlockEntity server = network();
        return server == null ? "Network is unreachable" : server.publish(id, hostname, name, description, script);
    }

    @Override
    public @Nullable String unpublish(String name) {
        ServerBlockEntity server = network();
        return server == null ? "Network is unreachable" : server.unpublish(id, name);
    }

    // Sensors and sound

    @Override
    public @Nullable String sensor(String name) {
        if (level == null) {
            return null;
        }
        long minutes = (clock() % 24000 + 6000) % 24000 * 60 / 1000;
        return switch (name) {
            case "hour" -> Long.toString(minutes / 60);
            case "time" -> String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
            case "weather" -> level.isThundering() ? "thunder" : level.isRaining() ? "rain" : "clear";
            case "light" -> Integer.toString(level.getMaxLocalRawBrightness(worldPosition));
            // Only how many, never who or where
            case "players" -> Long.toString(level.players().stream()
                    .filter(player -> !player.isSpectator()
                            && player.distanceToSqr(Vec3.atCenterOf(worldPosition)) <= 64)
                    .count());
            default -> null;
        };
    }

    @Override
    public boolean beep(int tone) {
        if (level == null) {
            return true;
        }
        if (level.getGameTime() - beeped < Limits.BEEP_INTERVAL) {
            return false;
        }
        beeped = level.getGameTime();
        level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS,
                0.5F, (float) Math.pow(2, (tone - 12) / 12.0));
        return true;
    }

    @Override
    public long clock() {
        return level == null ? 0 : level.getOverworldClockTime();
    }

    // Keeping the disk

    @Override
    protected boolean hasData() {
        return !history.isEmpty() || !hostname.equals(defaultHostname)
                || !files.save().equals(new FileSystem().save());
    }

    @Override
    protected void forgetPlace(CompoundTag data) {
        data.remove("link");
        data.remove("server");
        data.remove("redstone");
    }

    @Override
    protected void restored() {
        booted = false; // Run rc.local of the recovered disk
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        ServerBlockEntity server = joined == null ? null : serverAt(joined);
        if (server != null) {
            server.leave(id);
        }
        kernel.processes().forEach(process -> kernel.kill(process, 137));
    }

    // Host

    @Override
    public long time() {
        return level == null ? 0 : level.getGameTime();
    }

    @Override
    public String date() {
        long clock = clock();
        // Day time starts at six in the morning
        long minutes = (clock % 24000 + 6000) % 24000 * 60 / 1000;
        return String.format(Locale.ROOT, "Day %d %02d:%02d", clock / 24000 + 1, minutes / 60, minutes % 60);
    }

    @Override
    public String hostname() {
        return hostname;
    }

    @Override
    public @Nullable String setHostname(String name) {
        if (!name.matches("[a-z][a-z0-9-]{0,15}") || name.equals("all")) {
            return "invalid name (lowercase letters, digits and '-')";
        }
        ServerBlockEntity server = network();
        if (server != null && !name.equals(hostname) && server.peers(id).contains(name)) {
            return name + ": name already in use";
        }
        hostname = name;
        setChanged();
        network();
        return null;
    }

    @Override
    public boolean online() {
        return network() != null;
    }

    @Override
    public List<String> peers() {
        ServerBlockEntity server = network();
        return server == null ? List.of() : server.peers(id);
    }

    @Override
    public @Nullable String send(String target, int port, String text) {
        ServerBlockEntity server = network();
        return server == null ? "Network is unreachable" : server.send(id, target, port, text);
    }

    @Override
    public @Nullable Message receive(int port) {
        ServerBlockEntity server = network();
        return server == null ? null : server.receive(id, port);
    }

    private Direction direction(int side) {
        return Direction.from3DDataValue(side);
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
        BlockPos neighbor = worldPosition.relative(direction(side));
        return level.isLoaded(neighbor) ? level.getSignal(neighbor, direction(side)) : 0;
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
        BlockPos neighbor = worldPosition.relative(direction(side));
        level.updateNeighborsAt(worldPosition, block);
        if (level.isLoaded(neighbor)) {
            level.updateNeighborsAt(neighbor, block);
        }
        return true;
    }

    // Players looking at the screen

    /** Whether one more request from a player is accepted in this tick. */
    public boolean acceptAction() {
        long now = time();
        if (now != actionTick) {
            actionTick = now;
            actions = 0;
        }
        return ++actions <= MAX_ACTIONS_PER_TICK;
    }

    public void open(ServerPlayer player) {
        boot();
        refreshNetwork();
        watchers.removeIf(watcher -> watcher.getUUID().equals(player.getUUID()));
        watchers.add(player);
        send(player, snapshot(true));
    }

    public void stopWatching(ServerPlayer player) {
        watchers.removeIf(watcher -> watcher.getUUID().equals(player.getUUID()));
    }

    public boolean canUse(ServerPlayer player) {
        BlockState state = getBlockState();
        return !isRemoved() && player.isAlive() && !player.isSpectator() && player.level() == level
                && player.isWithinBlockInteractionRange(worldPosition, 4.0)
                && state.getBlock() instanceof ComputerBlock && ComputerBlock.isComplete(state);
    }

    private static void send(ServerPlayer player, ComputerStatePayload payload) {
        if (!player.isFakePlayer()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    private void sync() {
        if (watchers.isEmpty() || level == null) {
            return;
        }
        long now = level.getGameTime();
        // Changes are sent at most every other tick; once a second the network is looked at again
        boolean periodic = now % 20 == 0;
        if (now % 2 != 0 || !periodic && kernel.revision() == sentRevision) {
            return;
        }
        watchers.removeIf(player -> player.hasDisconnected() || !canUse(player));
        if (watchers.isEmpty()) {
            return;
        }
        sentRevision = kernel.revision();
        ComputerStatePayload payload = snapshot(false, sent);
        sent.clear();
        kernel.terminals().forEach(terminal ->
                sent.put(terminal.id(), new Sent(terminal.generation(), terminal.written())));
        // Once a second nothing may have changed at all
        if (!payload.equals(lastSent)) {
            lastSent = payload;
            watchers.forEach(player -> send(player, payload));
        }
    }

    /** What the screen shows. */
    public ComputerStatePayload snapshot(boolean open) {
        return snapshot(open, Map.of());
    }

    /** @param sent what each terminal had already sent, to leave it out */
    private ComputerStatePayload snapshot(boolean open, Map<Integer, Sent> sent) {
        boolean online = online();
        return new ComputerStatePayload(worldPosition, open, hostname, online, peers(),
                kernel.terminals().stream()
                        .map(terminal -> {
                            ComputerStatePayload.Term full = new ComputerStatePayload.Term(terminal.id(),
                                    terminal.generation(), terminal.written(), terminal.screen(), kernel.busy(terminal));
                            Sent before = sent.get(terminal.id());
                            return before == null || before.generation != terminal.generation()
                                    ? full : full.since(before.written);
                        })
                        .toList(),
                kernel.processes().stream()
                        .map(process -> new ComputerStatePayload.Process(process.pid, process.tty, process.command))
                        .toList(),
                List.copyOf(history));
    }

    // Saving

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("uuid", UUIDUtil.CODEC, id);
        output.putString("hostname", hostname);
        output.storeNullable("link", BlockPos.CODEC, link);
        output.storeNullable("server", BlockPos.CODEC, joined);
        output.store("files", Codec.unboundedMap(Codec.STRING, Codec.STRING), files.save());
        output.store("history", Codec.STRING.listOf(), List.copyOf(history));
        output.putIntArray("redstone", redstone.clone());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        id = input.read("uuid", UUIDUtil.CODEC).orElse(id);
        hostname = input.getStringOr("hostname", hostname);
        link = input.read("link", BlockPos.CODEC).orElse(null);
        joined = input.read("server", BlockPos.CODEC).orElse(null);
        input.read("files", Codec.unboundedMap(Codec.STRING, Codec.STRING)).ifPresent(files::load);
        history.clear();
        input.read("history", Codec.STRING.listOf()).ifPresent(history::addAll);
        input.getIntArray("redstone").ifPresent(saved -> System.arraycopy(saved, 0, redstone, 0, Math.min(saved.length, SIDES)));
    }
}
