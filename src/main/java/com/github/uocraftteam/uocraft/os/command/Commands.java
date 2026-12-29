package com.github.uocraftteam.uocraft.os.command;

import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Every built in command. */
public final class Commands {
    private static final Map<String, Supplier<Command>> COMMANDS = new LinkedHashMap<>();

    static {
        FileCommands.register();
        TextCommands.register();
        ShellCommands.register();
        ProcessCommands.register();
        DeviceCommands.register();
        PackageCommands.register();
        add("man", Manual::show);
        add("help", context -> {
            help(context);
            return 0;
        });
    }

    private Commands() {
    }

    /** For commands that do everything in one step. */
    static void add(String name, Command command) {
        COMMANDS.put(name, () -> command);
    }

    /** For commands that remember things between steps. */
    static void stateful(String name, Supplier<Command> factory) {
        COMMANDS.put(name, factory);
    }

    public static @Nullable Command create(String name) {
        Supplier<Command> factory = COMMANDS.get(name);
        return factory == null ? null : factory.get();
    }

    public static Set<String> names() {
        return Collections.unmodifiableSet(COMMANDS.keySet());
    }

    private static void help(Context context) {
        for (String line : List.of(
                "Files:     ls cd pwd cat mkdir rmdir touch rm cp mv find",
                "Text:      echo grep wc head tail seq sort uniq cut tr",
                "Shell:     read test [ export unset shift source sh exit",
                "           if while until for case | > >> < & ; && ||",
                "           name() { ...; }  local  return  $(cmd)  $((1+1))",
                "Processes: ps jobs kill wait sleep reboot",
                "Network:   send <host|all> <port> <text>",
                "           recv [-s] [-t secs] <port>   hosts",
                "Programs:  pkg list|publish|install|remove",
                "Devices:   redstone get|set <side> [0-15]",
                "           sensor [name]   beep [tone]",
                "Schedule:  /etc/crontab",
                "Other:     man whoami hostname date history clear",
                "Examples:  ls /usr/share/examples",
                "Tab completes, Ctrl+C stops, Ctrl+D ends input.")) {
            context.print(line);
        }
    }
}
