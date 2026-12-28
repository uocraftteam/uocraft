package com.github.uocraftteam.uocraft.os;

import org.jspecify.annotations.Nullable;

import java.util.List;

/** What the simulated system can see of the world around it. */
public interface Host {
    record Message(String from, String text) {
    }

    /** Game time, in ticks. */
    long time();

    /** The time of day of the world, as text. */
    String date();

    String hostname();

    /** @return an error message, or null if the name was changed */
    @Nullable String setHostname(String name);

    boolean online();

    /** Names of the other computers joined to the same server. */
    List<String> peers();

    /**
     * @param target a host name, or {@code all}
     * @return an error message, or null if it was sent
     */
    @Nullable String send(String target, int port, String text);

    /** @return the oldest message waiting on the port, or null if there is none */
    @Nullable Message receive(int port);

    /** @return the side with that name, from 0 to 5, or -1 */
    int side(String name);

    int redstoneInput(int side);

    int redstoneOutput(int side);

    /** @return false if that side already changed in this tick and the caller has to wait */
    boolean setRedstone(int side, int power);
}
