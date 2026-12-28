package com.github.uocraftteam.uocraft.computer;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Where the terminal of a player is: the computer in front of them and the ones they reached from it with ssh. */
public final class Session {
    public static final int MAX_HOPS = 4;

    static final class Shellspace {
        final UUID disk;
        final String name;
        String cwd = VirtualFileSystem.HOME;

        Shellspace(UUID disk, String name) {
            this.disk = disk;
            this.name = name;
        }
    }

    private final BlockPos pos;
    /** The first one is the computer itself, the last one is where commands run. */
    final List<Shellspace> stack = new ArrayList<>();

    public Session(BlockPos pos) {
        this.pos = pos.immutable();
        stack.add(new Shellspace(new UUID(0, 0), ""));
    }

    public BlockPos pos() {
        return pos;
    }

    Shellspace current() {
        return stack.getLast();
    }
}
