package com.github.uocraftteam.uocraft.computer.kernel;

/** One level of the stack of a {@link Task}: a piece of syntax tree being run. */
abstract class Frame {
    /** Returned by {@link #step} when nothing can be done until something else happens. */
    static final int BLOCKED = -1;

    final ShellState state;
    final Io io;

    Frame(ShellState state, Io io) {
        this.state = state;
        this.io = io;
    }

    /**
     * Does a small piece of work: pushes a child frame, or finishes this one.
     *
     * @return the cost of the work, or {@link #BLOCKED}
     */
    abstract int step(Kernel kernel, Task task);

    /** Called when the frame is thrown away before finishing. */
    void abort(Task task) {
    }
}
