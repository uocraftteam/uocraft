package com.github.uocraftteam.uocraft.computer.kernel;

import com.github.uocraftteam.uocraft.computer.Limits;
import com.github.uocraftteam.uocraft.computer.User;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;

/** One terminal window: what is on its screen and what has been typed and not read yet. */
public final class Terminal implements Input, Output {
    private final int id;
    private final StringBuilder screen = new StringBuilder();
    private final Deque<String> typed = new ArrayDeque<>();
    private boolean endOfInput;
    private final Runnable onChange;
    Proc shell;
    public final User user;
    /** How many computers were crossed with ssh to get here. */
    public final int hops;
    /** Where a remote terminal is shown, instead of its own screen. */
    private final @Nullable Output mirror;

    Terminal(int id, User user, int hops, @Nullable Output mirror, Runnable onChange) {
        this.id = id;
        this.user = user;
        this.hops = hops;
        this.mirror = mirror;
        this.onChange = onChange;
    }

    public int id() {
        return id;
    }

    public String screen() {
        return screen.length() <= Limits.SCROLLBACK ? screen.toString() : screen.substring(screen.length() - Limits.SCROLLBACK);
    }

    /** Whether one more line can wait to be read. */
    public boolean accepts() {
        return typed.size() < Limits.MAX_PENDING_INPUT;
    }

    void type(String line) {
        if (accepts()) {
            typed.add(line);
        }
    }

    void endInput() {
        endOfInput = true;
    }

    void discardInput() {
        typed.clear();
        endOfInput = false;
    }

    /** Whether somebody uses it from another computer. */
    public boolean remote() {
        return mirror != null;
    }

    /** Its shell has ended. */
    public boolean closed() {
        return shell.exit != null;
    }

    /** Its shell ended by itself, not because something killed it. */
    public boolean closedNormally() {
        return shell.finished;
    }

    void clear() {
        if (mirror instanceof Terminal terminal) {
            terminal.clear();
            return;
        }
        screen.setLength(0);
        onChange.run();
    }

    @Override
    public void write(String text) {
        if (mirror != null) {
            mirror.write(text);
            return;
        }
        screen.append(text);
        // Trimmed now and then, not on every write
        if (screen.length() > Limits.SCROLLBACK * 2) {
            int cut = screen.length() - Limits.SCROLLBACK;
            int line = screen.indexOf("\n", cut);
            screen.delete(0, line < 0 || line > cut + 200 ? cut : line + 1);
        }
        onChange.run();
    }

    @Override
    public String readLine() {
        String line = readSilently();
        if (line != END && line != WAIT) {
            write(line + "\n"); // Echoed when it is read
        }
        return line;
    }

    @Override
    public String readSilently() {
        String line = typed.poll();
        if (line != null) {
            return line;
        }
        if (endOfInput) {
            endOfInput = false;
            return END;
        }
        return WAIT;
    }
}
