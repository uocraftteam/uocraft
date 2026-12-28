package com.github.uocraftteam.uocraft.os.command;

import com.github.uocraftteam.uocraft.os.Host;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.github.uocraftteam.uocraft.os.kernel.Io;
import com.github.uocraftteam.uocraft.os.kernel.Kernel;
import com.github.uocraftteam.uocraft.os.kernel.ShellState;
import com.github.uocraftteam.uocraft.os.kernel.Task;

import java.util.List;

/** What a command works with. */
public record Context(Kernel kernel, Task task, ShellState state, Io io, List<String> argv) {
    public String name() {
        return argv.getFirst();
    }

    public List<String> arguments() {
        return argv.subList(1, argv.size());
    }

    public FileSystem files() {
        return kernel.files();
    }

    public Host host() {
        return kernel.host();
    }

    public String path(String argument) {
        return FileSystem.resolve(state.cwd, argument);
    }

    public void print(String line) {
        io.out().write(line + "\n");
    }

    public void error(String message) {
        io.err().write(name() + ": " + message + "\n");
    }
}
