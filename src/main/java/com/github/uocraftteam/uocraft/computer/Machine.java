package com.github.uocraftteam.uocraft.computer;

import org.jspecify.annotations.Nullable;

/** What the simulated system can see of the computer it runs on and the world around it. */
public interface Machine {
    record Message(String from, String text) {
    }

    /** Game time, in ticks. */
    long time();

    /** The time of day of the world, as text. */
    String date();

    String hostname();

    VirtualFileSystem disk();

    /** To be called after every change to the disk. */
    void diskChanged();

    /** Whether a user may do anything on this computer. */
    boolean isAdmin(User user);

    /** Who the processes started by the computer itself belong to. */
    User systemUser();

    /** Whether the user has this computer open right now. */
    boolean isWatching(User user);

    /** Whether there is a network. Cheap enough to be asked in every step. */
    boolean online();

    /** @return the oldest message waiting on the port, or null if there is none */
    @Nullable Message receive(int port);

    /** @return the side with that name, from 0 to 5, or -1 */
    int side(String name);

    int redstoneInput(int side);

    int redstoneOutput(int side);

    /** @return false if that side already changed in this tick and the caller has to wait */
    boolean setRedstone(int side, int power);
}
