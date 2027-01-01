package com.github.uocraftteam.uocraft.computer.command;

/** A built in command. It may keep state between steps, so each run needs its own instance. */
public interface Command {
    /** Call again later: there is nothing to do yet. */
    int WAIT = -1;
    /** Call again: there is more to do. */
    int AGAIN = -2;

    /** @return the exit status, {@link #WAIT} or {@link #AGAIN} */
    int step(Context context);

    /**
     * Ctrl+C was pressed.
     *
     * @return true if the command deals with it, false to be stopped as any other
     */
    default boolean interrupt() {
        return false;
    }

    /** The command was stopped before it finished. */
    default void close() {
    }
}
