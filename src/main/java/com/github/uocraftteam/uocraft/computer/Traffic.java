package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.block.custom.NetworkCableBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Makes the cables light up when something goes through them. It is only particles, which the server sends to the
 * players nearby: no block changes, and nothing runs every tick.
 */
public final class Traffic {
    /** Blocks of a path that light up. */
    public static final int MAX_BLOCKS = 96;
    /** Ticks before the same path can light up again. */
    public static final int COOLDOWN = 10;
    /** Paths that can light up in one tick. */
    public static final int MAX_PER_TICK = 6;

    private static final DustParticleOptions SPARK = new DustParticleOptions(0x4DFFD2, 1.3F);

    private static final class Recent {
        private final Map<List<BlockPos>, Long> paths = new HashMap<>();
        private long tick = -1;
        private int count;
    }

    private static final Map<ServerLevel, Recent> RECENT = new WeakHashMap<>();

    private Traffic() {
    }

    /** Returns whether it was shown: too frequent ones are dropped. */
    public static boolean show(ServerLevel level, List<BlockPos> path) {
        if (path.size() < 2) {
            return false;
        }
        Recent recent = RECENT.computeIfAbsent(level, key -> new Recent());
        long now = level.getGameTime();
        if (recent.tick != now) {
            recent.tick = now;
            recent.count = 0;
            recent.paths.values().removeIf(time -> now - time >= COOLDOWN);
        }
        List<BlockPos> ends = List.of(path.getFirst(), path.getLast());
        if (recent.count >= MAX_PER_TICK || recent.paths.containsKey(ends)) {
            return false;
        }
        recent.count++;
        recent.paths.put(ends, now);
        for (BlockPos pos : path.subList(0, Math.min(path.size(), MAX_BLOCKS))) {
            double height = level.getBlockState(pos).getBlock() instanceof NetworkCableBlock ? 0.28 : 1.1;
            level.sendParticles(SPARK, pos.getX() + 0.5, pos.getY() + height, pos.getZ() + 0.5, 7, 0.22, 0.04, 0.22, 0);
        }
        return true;
    }
}
