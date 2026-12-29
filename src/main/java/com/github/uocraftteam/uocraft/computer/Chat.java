package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Messages between computers of the same network. Each computer keeps its own history in a file of its disk, so it
 * travels with it. Each line is "from|to|player|text".
 */
public final class Chat {
    public static final String HISTORY_FILE = "/var/log/chat";
    public static final String UNREAD_FILE = "/var/log/unread";
    public static final String SETTING_FILE = "/etc/mesg";
    public static final int MAX_MESSAGES = 30;
    public static final int MAX_TEXT = 120;
    /** Messages a player can send in {@link #WINDOW_TICKS}. */
    public static final int MAX_PER_WINDOW = 5;
    public static final int WINDOW_TICKS = 40;
    public static final String ALL = "all";

    private record Burst(long start, int count) {
    }

    private static final Map<UUID, Burst> BURSTS = new HashMap<>();

    private Chat() {
    }

    public static boolean accepts(ComputerBlockEntity computer) {
        return !content(computer, SETTING_FILE).strip().equals("n");
    }

    public static List<String> history(ComputerBlockEntity computer) {
        return content(computer, HISTORY_FILE).lines().toList();
    }

    public static int unread(ComputerBlockEntity computer) {
        String count = content(computer, UNREAD_FILE).strip();
        return TextCommands.isNumber(count) ? Math.min(MAX_MESSAGES, Integer.parseInt(count)) : 0;
    }

    public static void markRead(ComputerBlockEntity computer) {
        if (unread(computer) > 0) {
            store(computer, UNREAD_FILE, "0\n");
        }
    }

    private static String content(ComputerBlockEntity computer, String path) {
        try {
            return computer.disk().read(path);
        } catch (FsException e) {
            return "";
        }
    }

    private static boolean store(ComputerBlockEntity computer, String path, String content) {
        try {
            computer.disk().mkdir(VirtualFileSystem.parent(path), true);
            computer.disk().write(path, content, false);
            computer.diskChanged();
            return true;
        } catch (FsException e) {
            return false;
        }
    }

    /** Adds a line, forgetting the oldest ones when there is no room. */
    private static boolean append(ComputerBlockEntity computer, String line) {
        List<String> lines = new ArrayList<>(history(computer));
        lines.add(line);
        while (lines.size() > MAX_MESSAGES) {
            lines.removeFirst();
        }
        while (!lines.isEmpty()) {
            if (store(computer, HISTORY_FILE, String.join("\n", lines) + "\n")) {
                return true;
            }
            lines.removeFirst();
        }
        return false;
    }

    /** Sends a message from a computer to another one, or to all. Returns what went wrong, or null. */
    public static @Nullable String send(ServerPlayer player, Lan lan, ComputerBlockEntity from, String to, String text) {
        Lan.Host sender = lan.hostOf(from);
        if (sender == null) {
            return "Network is unreachable";
        }
        String message = VirtualFileSystem.clean(text).replace('\n', ' ').strip();
        if (message.isEmpty() || message.length() > MAX_TEXT) {
            return message.isEmpty() ? "empty message" : "message too long";
        }
        List<Lan.Host> targets = new ArrayList<>();
        if (to.equals(ALL)) {
            lan.hosts().stream()
                    .filter(host -> host.computer() != null && host.computer() != from && accepts(host.computer()))
                    .forEach(targets::add);
            if (targets.isEmpty()) {
                return "nobody is listening";
            }
        } else {
            var host = lan.find(to);
            if (host.isEmpty()) {
                return to + ": Name or service not known";
            }
            if (!host.get().up()) {
                return to + ": Host is down";
            }
            if (host.get().computer() == null || host.get().computer() == from) {
                return to + ": cannot receive messages";
            }
            if (!accepts(host.get().computer())) {
                return to + " has messages disabled";
            }
            targets.add(host.get());
        }
        long now = player.level().getGameTime();
        Burst burst = BURSTS.get(player.getUUID());
        if (burst == null || now - burst.start() >= WINDOW_TICKS || now < burst.start()) {
            burst = new Burst(now, 0);
        }
        if (burst.count() >= MAX_PER_WINDOW) {
            return "too many messages, wait a moment";
        }
        BURSTS.put(player.getUUID(), new Burst(burst.start(), burst.count() + 1));

        String line = sender.name() + "|" + (to.equals(ALL) ? ALL : targets.getFirst().name()) + "|"
                + player.getGameProfile().name() + "|" + message;
        boolean delivered = false;
        for (Lan.Host target : targets) {
            ComputerBlockEntity computer = target.computer();
            if (append(computer, line)) {
                delivered = true;
                store(computer, UNREAD_FILE, Math.min(MAX_MESSAGES, unread(computer) + 1) + "\n");
                lan.traffic(from, target);
                ComputerServer.notifyViewers(computer, sender.name(), message);
            }
        }
        if (!delivered) {
            return "No space left on device";
        }
        append(from, line);
        return null;
    }
}
