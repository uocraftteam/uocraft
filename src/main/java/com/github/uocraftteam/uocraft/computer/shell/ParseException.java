package com.github.uocraftteam.uocraft.computer.shell;

public final class ParseException extends RuntimeException {
    /** The source ended too soon: more lines could complete it. */
    private final boolean incomplete;

    ParseException(String message, boolean incomplete) {
        super(message, null, false, false);
        this.incomplete = incomplete;
    }

    public boolean incomplete() {
        return incomplete;
    }
}
