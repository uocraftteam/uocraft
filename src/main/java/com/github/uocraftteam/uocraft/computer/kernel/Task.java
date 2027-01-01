package com.github.uocraftteam.uocraft.computer.kernel;

import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * A thread of execution of a process. Its stack of frames holds everything needed to go on,
 * so it can stop at any point and continue in a later tick, without Java threads.
 */
public final class Task {
    public final Proc process;
    final Deque<Frame> stack = new ArrayDeque<>();
    /** Exit status of the last frame that finished. */
    int status;
    /** Extra work done by the current step. */
    int extraCost;
    /** The ends of the pipes this task holds, closed when it ends. */
    @Nullable Pipe readEnd;
    @Nullable Pipe writeEnd;

    Task(Proc process) {
        this.process = process;
    }

    boolean done() {
        return stack.isEmpty();
    }

    void push(Frame frame) {
        if (stack.size() >= com.github.uocraftteam.uocraft.computer.Limits.MAX_STACK) {
            throw new com.github.uocraftteam.uocraft.computer.ShellError("sh: too much recursion");
        }
        stack.push(frame);
    }

    /** Ends the frame on top with an exit status. */
    void finish(int exitStatus) {
        Frame frame = stack.pop();
        frame.state.status = exitStatus;
        status = exitStatus;
        if (stack.isEmpty()) {
            closePipes();
        }
    }

    /** Ends the whole task, whatever it was doing. */
    void abort(int exitStatus) {
        while (!stack.isEmpty()) {
            stack.pop().abort(this);
        }
        status = exitStatus;
        closePipes();
    }

    private void closePipes() {
        if (readEnd != null) {
            readEnd.readerClosed = true;
        }
        if (writeEnd != null) {
            writeEnd.writerClosed = true;
        }
    }

    public void charge(int cost) {
        extraCost += cost;
    }
}
