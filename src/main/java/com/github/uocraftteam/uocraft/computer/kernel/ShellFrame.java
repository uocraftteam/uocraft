package com.github.uocraftteam.uocraft.computer.kernel;

import com.github.uocraftteam.uocraft.computer.Limits;
import com.github.uocraftteam.uocraft.computer.UserFiles;
import com.github.uocraftteam.uocraft.computer.VirtualFileSystem;
import com.github.uocraftteam.uocraft.computer.shell.Node;
import com.github.uocraftteam.uocraft.computer.shell.ParseException;
import com.github.uocraftteam.uocraft.computer.shell.Parser;

/** The interactive shell of a terminal: prompts, reads a line, runs it, and again. */
final class ShellFrame extends Frame {
    private final Terminal terminal;
    private final StringBuilder pending = new StringBuilder();
    private boolean prompted;

    ShellFrame(ShellState state, Terminal terminal) {
        super(state, new Io(terminal, terminal, terminal));
        this.terminal = terminal;
    }

    void reset() {
        pending.setLength(0);
        prompted = false;
    }

    String prompt(Kernel kernel) {
        String cwd = state.cwd;
        if (VirtualFileSystem.isWithin(cwd, UserFiles.HOME)) {
            cwd = "~" + cwd.substring(UserFiles.HOME.length());
        }
        return state.user.name() + "@" + kernel.machine().hostname() + ":" + cwd + "$ ";
    }

    @Override
    int step(Kernel kernel, Task task) {
        if (!prompted) {
            terminal.write(pending.isEmpty() ? prompt(kernel) : "> ");
            prompted = true;
            return 1;
        }
        String line = terminal.readLine();
        if (line == Input.WAIT) {
            return BLOCKED;
        }
        if (line == Input.END) {
            terminal.write("exit\n");
            kernel.exit(task, state.status);
            return 1;
        }
        prompted = false;
        kernel.remember(state.user, line);
        pending.append(line).append('\n');
        Node.Seq script;
        try {
            script = Parser.parse(pending.toString());
        } catch (ParseException e) {
            if (!e.incomplete() || pending.length() > Limits.MAX_SOURCE) {
                terminal.write("sh: " + e.getMessage() + "\n");
                state.status = 2;
                pending.setLength(0);
            }
            return 2;
        }
        pending.setLength(0);
        task.push(Frames.of(script, state, io));
        return 2;
    }
}
