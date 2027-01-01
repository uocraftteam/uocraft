package com.github.uocraftteam.uocraft.computer;

/** A command or the shell failed. The message is printed as is, in Unix style. */
public final class ShellError extends RuntimeException {
    public ShellError(String message) {
        super(message, null, false, false);
    }
}
