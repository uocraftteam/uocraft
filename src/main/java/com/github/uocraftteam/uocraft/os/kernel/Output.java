package com.github.uocraftteam.uocraft.os.kernel;

public interface Output {
    Output NULL = text -> {
    };

    void write(String text);

    /** Whoever writes here has to wait. */
    default boolean full() {
        return false;
    }

    /** Nobody will ever read what is written here. */
    default boolean broken() {
        return false;
    }
}
