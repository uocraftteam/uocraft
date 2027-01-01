package com.github.uocraftteam.uocraft.computer.kernel;

import com.github.uocraftteam.uocraft.computer.ShellError;
import com.github.uocraftteam.uocraft.computer.command.Command;
import com.github.uocraftteam.uocraft.computer.command.Context;

import java.util.List;

/** Runs a built in command, which may take many steps. */
final class CommandFrame extends Frame {
    private final Command command;
    private final List<String> argv;

    CommandFrame(ShellState state, Io io, Command command, List<String> argv) {
        super(state, io);
        this.command = command;
        this.argv = argv;
    }

    Command command() {
        return command;
    }

    @Override
    void abort(Task task) {
        command.close();
    }

    @Override
    int step(Kernel kernel, Task task) {
        if (io.out().broken()) {
            task.abort(141); // Broken pipe
            return 1;
        }
        if (io.out().full()) {
            return BLOCKED;
        }
        int result;
        try {
            result = command.step(new Context(kernel, task, state, io, argv));
        } catch (ShellError e) {
            io.err().write(e.getMessage() + "\n");
            result = 1;
        }
        if (result == Command.WAIT) {
            return BLOCKED;
        }
        // The command may have killed its own process
        if (result != Command.AGAIN && task.stack.peek() == this) {
            task.finish(result);
        }
        return 1;
    }
}
