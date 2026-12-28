package com.github.uocraftteam.uocraft.computer;

/** A failed file operation. The message is the Unix one, such as "No such file or directory". */
public final class FsException extends Exception {
    public FsException(String message) {
        super(message, null, false, false);
    }
}
