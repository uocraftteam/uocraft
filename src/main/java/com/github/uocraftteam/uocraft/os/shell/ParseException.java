package com.github.uocraftteam.uocraft.os.shell;

public final class ParseException extends RuntimeException {
    /** The source ended too soon: more lines could complete it. */
    private final boolean incomplete;

    private final int line;

    ParseException(String message, boolean incomplete, int line) {
        super(message, null, false, false);
        this.incomplete = incomplete;
        this.line = line;
    }

    /** The line of the source, from 1, where the error is. */
    public int line() {
        return line;
    }

    public boolean incomplete() {
        return incomplete;
    }
}
