package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.block.custom.NetworkCableBlock;
import com.github.uocraftteam.uocraft.block.custom.ServerBlock;
import com.github.uocraftteam.uocraft.block.custom.TableBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The blocks wired together with a given one. It is only worked out when something changes or when a computer is used,
 * never every tick, and it never loads chunks: whatever is in an unloaded one is not part of the network.
 *
 * @param servers   sorted, so the first one is the one in charge
 * @param saturated the network has more than {@link #MAX_BLOCKS} blocks, so none of it works
 */
public record NetworkGraph(List<BlockPos> computers, List<BlockPos> tables, List<BlockPos> servers, boolean saturated) {
    /** Cables, tables, computers and servers that one network may have. */
    public static final int MAX_BLOCKS = 512;

    private static final class Refreshed {
        private long time = -1;
        private final Set<BlockPos> positions = new HashSet<>();
    }

    private static final Map<ServerLevel, Refreshed> REFRESHED = new WeakHashMap<>();

    public boolean online() {
        return !saturated && !servers.isEmpty();
    }

    public static NetworkGraph scan(LevelReader level, BlockPos start) {
        return scan(level, start, level.getBlockState(start), null);
    }

    /** As if {@code start} held {@code startState}, which is needed while that block is being placed. */
    public static NetworkGraph scan(LevelReader level, BlockPos start, BlockState startState) {
        return scan(level, start, startState, null);
    }

    private static NetworkGraph scan(LevelReader level, BlockPos start, BlockState startState, Set<BlockPos> visitedOut) {
        List<BlockPos> computers = new ArrayList<>();
        List<BlockPos> tables = new ArrayList<>();
        List<BlockPos> servers = new ArrayList<>();
        Map<BlockPos, BlockState> states = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        boolean saturated = false;

        if (isPart(startState)) {
            states.put(start.immutable(), startState);
            queue.add(start.immutable());
        }
        while (!queue.isEmpty()) {
            BlockPos pos = queue.remove();
            BlockState state = states.get(pos);
            Block block = state.getBlock();
            if (block instanceof ComputerBlock) {
                computers.add(pos);
            } else if (block instanceof TableBlock) {
                tables.add(pos);
            } else if (block instanceof ServerBlock) {
                servers.add(pos);
            }

            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                if (states.containsKey(next) || !level.hasChunkAt(next)) {
                    continue;
                }
                BlockState nextState = level.getBlockState(next);
                if (!linked(state, side, nextState)) {
                    continue;
                }
                if (states.size() >= MAX_BLOCKS) {
                    saturated = true;
                    continue;
                }
                states.put(next, nextState);
                queue.add(next);
            }
        }
        if (visitedOut != null) {
            visitedOut.addAll(states.keySet());
        }
        Collections.sort(computers);
        Collections.sort(servers);
        return new NetworkGraph(computers, tables, servers, saturated);
    }

    /** The shortest way between two blocks of a network, both included, or nothing if there is none. */
    public static List<BlockPos> path(LevelReader level, BlockPos from, BlockPos to) {
        Map<BlockPos, BlockPos> previous = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        previous.put(from.immutable(), from.immutable());
        queue.add(from.immutable());
        while (!queue.isEmpty() && previous.size() <= MAX_BLOCKS) {
            BlockPos pos = queue.remove();
            if (pos.equals(to)) {
                List<BlockPos> path = new ArrayList<>();
                for (BlockPos step = pos; !step.equals(from); step = previous.get(step)) {
                    path.add(step);
                }
                path.add(from.immutable());
                Collections.reverse(path);
                return path;
            }
            BlockState state = level.getBlockState(pos);
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                if (!previous.containsKey(next) && level.hasChunkAt(next) && linked(state, side, level.getBlockState(next))) {
                    previous.put(next, pos);
                    queue.add(next);
                }
            }
        }
        return List.of();
    }

    private static boolean isPart(BlockState state) {
        Block block = state.getBlock();
        return block instanceof ComputerBlock || block instanceof TableBlock || block instanceof ServerBlock
                || block instanceof NetworkCableBlock;
    }

    /** Whether two neighbor blocks are wired, {@code side} going from the first to the second. Symmetric. */
    private static boolean linked(BlockState from, Direction side, BlockState to) {
        if (!isPart(to)) {
            return false;
        }
        Block a = from.getBlock();
        Block b = to.getBlock();
        if (a instanceof NetworkCableBlock || b instanceof NetworkCableBlock) {
            return true;
        }
        if (a instanceof ComputerBlock && b instanceof ServerBlock) {
            return side == from.getValue(ComputerBlock.FACING).getOpposite(); // The server is right behind
        }
        if (a instanceof ServerBlock && b instanceof ComputerBlock) {
            return side.getOpposite() == to.getValue(ComputerBlock.FACING).getOpposite();
        }
        if (a instanceof ComputerBlock && b instanceof TableBlock) {
            return side == Direction.DOWN;
        }
        if (a instanceof TableBlock && b instanceof ComputerBlock) {
            return side == Direction.UP;
        }
        if (a instanceof TableBlock && b instanceof TableBlock) {
            Direction facing = from.getValue(TableBlock.FACING);
            return to.getValue(TableBlock.FACING) == facing
                    && (side == facing.getClockWise() || side == facing.getCounterClockWise());
        }
        return (a instanceof TableBlock && b instanceof ServerBlock || a instanceof ServerBlock && b instanceof TableBlock)
                && side.getAxis().isHorizontal();
    }

    /** Makes the computers and tables wired to {@code pos} show whether they have network. Once per tick and network. */
    public static void refresh(ServerLevel level, BlockPos pos) {
        Refreshed refreshed = REFRESHED.computeIfAbsent(level, key -> new Refreshed());
        if (refreshed.time != level.getGameTime()) {
            refreshed.time = level.getGameTime();
            refreshed.positions.clear();
        }
        if (!refreshed.positions.contains(pos)) {
            scan(level, pos, level.getBlockState(pos), refreshed.positions).apply(level);
        }
    }

    public void apply(ServerLevel level) {
        boolean online = online();
        for (BlockPos pos : computers) {
            set(level, pos, ComputerBlock.CONNECTED_TO_SERVER, online);
        }
        for (BlockPos pos : tables) {
            set(level, pos, TableBlock.NETWORK, online);
        }
    }

    private static void set(ServerLevel level, BlockPos pos, BooleanProperty property, boolean value) {
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(property) && state.getValue(property) != value) {
            level.setBlock(pos, state.setValue(property, value), Block.UPDATE_ALL);
        }
    }
}
