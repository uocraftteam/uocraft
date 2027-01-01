package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.computer.Limits;
import net.minecraft.server.level.ServerLevel;

/** Shares the work of one server tick among the computers that have something running. */
final class TickBudget {
    private static int tick = -1;
    private static int computers;
    private static int computersLastTick = 1;
    private static int used;

    private TickBudget() {
    }

    static int share(ServerLevel level) {
        int now = level.getServer().getTickCount();
        if (now != tick) {
            tick = now;
            computersLastTick = Math.max(1, computers);
            computers = 0;
            used = 0;
        }
        computers++;
        int share = Math.min(Limits.COMPUTER_BUDGET, Math.max(1, Limits.GLOBAL_BUDGET / computersLastTick));
        return Math.max(0, Math.min(share, Limits.GLOBAL_BUDGET - used));
    }

    static void spend(int work) {
        used += work;
    }
}
