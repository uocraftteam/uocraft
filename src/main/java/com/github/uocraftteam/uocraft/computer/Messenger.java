package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.block.custom.ServerBlockEntity;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Optional;

/** Messages between the players of a network: live ones, for who has a computer open, and mail. */
public final class Messenger {
    public enum Result {
        OK("", ""),
        NO_NETWORK("no_network", "Network is unreachable"),
        NO_USER("no_user", "No such user"),
        NOT_HERE("not_here", "not logged in"),
        FULL("mailbox_full", "Mailbox full"),
        EMPTY("empty_message", "Empty message"),
        TOO_FAST("too_fast", "Resource temporarily unavailable");

        /** What the windows translate. */
        public final String key;
        /** What the commands print. */
        public final String message;

        Result(String key, String message) {
            this.key = key;
            this.message = message;
        }
    }

    /** A player who has a computer of the network open. */
    public record Online(ServerPlayer player, ComputerBlockEntity computer) {
        public String name() {
            return player.getGameProfile().name();
        }
    }

    private Messenger() {
    }

    public static List<Online> online(Lan lan) {
        return lan.computers().stream()
                .flatMap(computer -> computer.watchers().stream().map(player -> new Online(player, computer)))
                .toList();
    }

    private static String clean(String text) {
        String line = VirtualFileSystem.clean(text).replace('\n', ' ').strip();
        return line.length() > Limits.MAX_MESSAGE ? line.substring(0, Limits.MAX_MESSAGE) : line;
    }

    /** Sends a live message to a player, or to everybody else if {@code to} is empty. */
    public static Result chat(Lan lan, User from, String to, String text) {
        String message = clean(text);
        if (message.isEmpty()) {
            return Result.EMPTY;
        }
        if (!lan.online()) {
            return Result.NO_NETWORK;
        }
        List<Online> targets = online(lan).stream()
                .filter(online -> to.isEmpty() ? !online.player().getUUID().equals(from.id()) : online.name().equalsIgnoreCase(to))
                .toList();
        if (targets.isEmpty() && !to.isEmpty()) {
            return Result.NOT_HERE;
        }
        if (!lan.local().mayNotify()) {
            return Result.TOO_FAST;
        }
        targets.forEach(online -> online.computer().notify(online.player(), to.isEmpty() ? "wall" : "chat", from.name(), message));
        return Result.OK;
    }

    public static Result mail(Lan lan, User from, String to, String text) {
        String message = clean(text);
        if (message.isEmpty()) {
            return Result.EMPTY;
        }
        ServerBlockEntity server = lan.server();
        if (server == null) {
            return Result.NO_NETWORK;
        }
        Optional<Mailboxes.Account> account = server.mailboxes().find(to);
        if (account.isEmpty()) {
            return Result.NO_USER;
        }
        if (!lan.local().mayNotify()) {
            return Result.TOO_FAST;
        }
        if (!server.mailboxes().deliver(account.get(), new Mailboxes.Mail(from.name(), lan.local().date(), message))) {
            return Result.FULL;
        }
        online(lan).stream().filter(online -> online.player().getUUID().equals(account.get().id()))
                .forEach(online -> online.computer().notify(online.player(), "mail", from.name(), message));
        return Result.OK;
    }
}
