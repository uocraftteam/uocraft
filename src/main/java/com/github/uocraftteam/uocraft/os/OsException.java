package com.github.uocraftteam.uocraft.os;

/** A Unix style error; the message is the reason, such as "No such file or directory". */
public final class OsException extends Exception {
    public OsException(String message) {
        super(message, null, false, false);
    }
}
