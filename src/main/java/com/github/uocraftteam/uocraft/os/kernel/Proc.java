package com.github.uocraftteam.uocraft.os.kernel;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** An entry of the process table. Not called Process to avoid the class of the JDK. */
public final class Proc {
    public final int pid;
    public final String command;
    /** The terminal it writes to, or 0. */
    public final int tty;
    /** Started with {@code &}. */
    public final boolean background;
    /** Null once the parent has ended on its own. */
    @Nullable Proc parent;
    final List<Task> tasks = new ArrayList<>();
    /** Job number in its terminal, or 0. */
    int job;
    @Nullable Integer exit;
    /** Sent to the background from the prompt, or born from such a process: Ctrl+C leaves it alone. */
    boolean detached;

    Proc(int pid, @Nullable Proc parent, String command, int tty, boolean background) {
        this.pid = pid;
        this.parent = parent;
        this.command = command;
        this.tty = tty;
        this.background = background;
    }

    public int parentPid() {
        return parent == null ? 1 : parent.pid;
    }

    public int job() {
        return job;
    }
}
