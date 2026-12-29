package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** What the Tab key writes: names of commands, machines and files. */
public final class Completion {
    /** @param text what there is now before the cursor, and the choices when there are several */
    public record Result(String text, List<String> choices) {
    }

    private static final Set<String> HOST_COMMANDS = Set.of("ssh", "ping", "nmap", "traceroute", "msg", "curl", "scp");
    private static final String SEPARATORS = " |;&>";

    private Completion() {
    }

    static Result complete(String text, VirtualFileSystem disk, String cwd, List<String> hosts) {
        int start = text.length();
        while (start > 0 && SEPARATORS.indexOf(text.charAt(start - 1)) < 0) {
            start--;
        }
        String word = text.substring(start);
        String before = text.substring(0, start).stripTrailing();
        boolean command = before.isEmpty() || "|;&".indexOf(before.charAt(before.length() - 1)) >= 0;
        List<String> choices = new ArrayList<>();
        int slash = word.lastIndexOf('/');
        String prefix = word.substring(slash + 1);
        if (command && slash < 0) {
            Manual.commands().stream().filter(name -> name.startsWith(word)).forEach(name -> choices.add(name + " "));
        } else {
            int from = Math.max(Math.max(before.lastIndexOf('|'), before.lastIndexOf(';')), before.lastIndexOf('&')) + 1;
            String first = before.substring(from).strip().split(" ", 2)[0];
            if (slash < 0 && HOST_COMMANDS.contains(first)) {
                hosts.stream().filter(name -> name.startsWith(word)).forEach(name -> choices.add(name + " "));
            }
            String typed = word.substring(0, slash + 1);
            String directory = VirtualFileSystem.normalize(cwd,
                    typed.startsWith("~/") ? VirtualFileSystem.HOME + typed.substring(1) : typed);
            if (disk.isDirectory(directory)) {
                try {
                    for (String name : disk.list(directory)) {
                        if (name.startsWith(prefix) && (!name.startsWith(".") || prefix.startsWith("."))) {
                            boolean folder = disk.isDirectory(VirtualFileSystem.normalize(directory, name));
                            choices.add(name + (folder ? "/" : " "));
                        }
                    }
                } catch (FsException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        if (choices.isEmpty()) {
            return new Result(text, List.of());
        }
        String common = choices.getFirst();
        for (String choice : choices) {
            int length = 0;
            while (length < Math.min(common.length(), choice.length()) && common.charAt(length) == choice.charAt(length)) {
                length++;
            }
            common = common.substring(0, length);
        }
        String head = text.substring(0, start) + word.substring(0, slash + 1);
        String completed = common.length() > prefix.length() ? head + common : text;
        return new Result(completed, choices.size() > 1 ? choices.stream().map(String::strip).toList() : List.of());
    }

    /** Completes on the computer where the terminal is. */
    public static Result complete(Session session, Lan lan, ComputerBlockEntity local, String text) {
        VirtualFileSystem disk = local.disk();
        if (session.stack.size() > 1) {
            var remote = lan.byDisk(session.current().disk);
            if (remote.isEmpty()) {
                return new Result(text, List.of());
            }
            disk = remote.get().computer().disk();
        }
        return complete(text, disk, session.current().cwd, lan.hosts().stream().filter(Lan.Host::up).map(Lan.Host::name).toList());
    }
}
