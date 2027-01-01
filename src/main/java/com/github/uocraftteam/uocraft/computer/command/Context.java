package com.github.uocraftteam.uocraft.computer.command;

import com.github.uocraftteam.uocraft.computer.Machine;
import com.github.uocraftteam.uocraft.computer.User;
import com.github.uocraftteam.uocraft.computer.UserFiles;
import com.github.uocraftteam.uocraft.computer.kernel.Io;
import com.github.uocraftteam.uocraft.computer.kernel.Kernel;
import com.github.uocraftteam.uocraft.computer.kernel.ShellState;
import com.github.uocraftteam.uocraft.computer.kernel.Task;

import java.util.List;

/** What a command works with. */
public record Context(Kernel kernel, Task task, ShellState state, Io io, List<String> argv) {
    public String name() {
        return argv.getFirst();
    }

    public List<String> arguments() {
        return argv.subList(1, argv.size());
    }

    public UserFiles files() {
        return kernel.files(user());
    }

    public User user() {
        return state.user;
    }

    public Machine machine() {
        return kernel.machine();
    }

    public String path(String argument) {
        return UserFiles.resolve(state.cwd, argument);
    }

    public void print(String line) {
        io.out().write(line + "\n");
    }

    public void error(String message) {
        io.err().write(name() + ": " + message + "\n");
    }
}
