package com.github.uocraftteam.uocraft.os.kernel;

import com.github.uocraftteam.uocraft.os.Limits;

import java.util.ArrayDeque;
import java.util.Deque;

/** One terminal window: what is on its screen and what has been typed and not read yet. */
public final class Terminal implements Input, Output {
    private final int id;
    private final StringBuilder screen = new StringBuilder();
    private final Deque<String> typed = new ArrayDeque<>();
    private boolean endOfInput;
    /** Characters written since the last clear, and how many times it was cleared. */
    private long written;
    private int generation;
    private Runnable onChange = () -> {
    };
    Proc shell;

    Terminal(int id, Runnable onChange) {
        this.id = id;
        this.onChange = onChange;
    }

    public int id() {
        return id;
    }

    public String screen() {
        return screen.length() <= Limits.SCROLLBACK ? screen.toString() : screen.substring(screen.length() - Limits.SCROLLBACK);
    }

    /** Where the text of {@link #screen} ends, counted from the last clear. */
    public long written() {
        return written;
    }

    public int generation() {
        return generation;
    }

    void type(String line) {
        if (typed.size() < Limits.MAX_PENDING_INPUT) {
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

    void clear() {
        screen.setLength(0);
        written = 0;
        generation++;
        onChange.run();
    }

    @Override
    public void write(String text) {
        screen.append(text);
        written += text.length();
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
        String line = typed.poll();
        if (line != null) {
            write(line + "\n"); // Echoed when it is read
            return line;
        }
        if (endOfInput) {
            endOfInput = false;
            return END;
        }
        return WAIT;
    }
}
