package com.github.uocraftteam.uocraft.computer.kernel;

import com.github.uocraftteam.uocraft.computer.shell.Node;
import org.jspecify.annotations.Nullable;

/** Runs something on a copy of the state. {@code exit} inside only leaves this. */
final class SubshellFrame extends Frame {
    private final Node node;
    @Nullable ShellState child;
    private @Nullable ShellState prepared;

    SubshellFrame(ShellState state, Io io, Node node) {
        super(state, io);
        this.node = node;
    }

    /** With a state of its own, as a script has. */
    SubshellFrame(ShellState state, Io io, Node node, ShellState own) {
        this(state, io, node);
        this.prepared = own;
    }

    @Override
    int step(Kernel kernel, Task task) {
        if (child == null) {
            child = prepared != null ? prepared : state.copy();
            task.push(Frames.of(node, child, io));
            return 3;
        }
        task.finish(child.status);
        return 1;
    }
}
