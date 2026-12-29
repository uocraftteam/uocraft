package com.github.uocraftteam.uocraft.os.command;

import com.github.uocraftteam.uocraft.os.Host;
import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.ShellError;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;

import java.util.List;

/** {@code pkg}: the library of programs of the server. */
public final class PackageCommands {
    /** Where installed programs go; it is in {@code PATH}. */
    public static final String BIN = FileSystem.HOME + "/bin";

    private PackageCommands() {
    }

    static void register() {
        Commands.add("pkg", PackageCommands::run);
    }

    private static int run(Context context) {
        List<String> arguments = context.arguments();
        String action = arguments.isEmpty() ? "" : arguments.getFirst();
        context.task().charge(20);
        switch (action) {
            case "list" -> {
                List<Host.Package> packages = packages(context.host());
                for (Host.Package program : packages) {
                    context.print(program.name() + " v" + program.version() + " (" + program.author() + ") "
                            + program.description());
                }
                return 0;
            }
            case "publish" -> {
                if (arguments.size() < 2) {
                    break;
                }
                String path = context.path(arguments.get(1));
                publish(context.files(), context.host(), path, String.join(" ", arguments.subList(2, arguments.size())));
                context.print("published " + programName(path));
                return 0;
            }
            case "install" -> {
                if (arguments.size() != 2) {
                    break;
                }
                context.print("installed " + install(context.files(), context.host(), arguments.get(1)));
                return 0;
            }
            case "remove" -> {
                if (arguments.size() != 2) {
                    break;
                }
                remove(context.host(), arguments.get(1));
                context.print("removed " + arguments.get(1));
                return 0;
            }
            default -> {
            }
        }
        context.error("usage: pkg list | publish <script> [description] | install <name> | remove <name>");
        return 2;
    }

    private static List<Host.Package> packages(Host host) {
        List<Host.Package> packages = host.packages();
        if (packages == null) {
            throw new ShellError("pkg: Network is unreachable");
        }
        return packages;
    }

    private static String programName(String path) {
        String name = FileSystem.name(path);
        return name.endsWith(".sh") ? name.substring(0, name.length() - 3) : name;
    }

    public static void publish(FileSystem files, Host host, String path, String description) {
        String name = programName(path);
        if (!name.matches("[a-z][a-z0-9_-]{0,23}") || Commands.create(name) != null) {
            throw new ShellError("pkg: " + name + ": invalid name (lowercase, and not a command)");
        }
        String script;
        try {
            script = files.read(path);
        } catch (ShellError e) {
            throw new ShellError("pkg: " + path + ": " + e.getMessage());
        }
        if (script.length() > Limits.MAX_PACKAGE_SIZE) {
            throw new ShellError("pkg: program too large");
        }
        String text = description.replaceAll("\\p{Cntrl}", " ").strip();
        String error = host.publish(name, text.substring(0, Math.min(text.length(), Limits.MAX_DESCRIPTION)), script);
        if (error != null) {
            throw new ShellError("pkg: " + error);
        }
    }

    /** Copies a program to {@link #BIN}. It is not run. @return where it went */
    public static String install(FileSystem files, Host host, String name) {
        Host.Package program = packages(host).stream()
                .filter(candidate -> candidate.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new ShellError("pkg: " + name + ": no such program"));
        String path = BIN + "/" + program.name();
        try {
            if (!files.isDirectory(BIN)) {
                files.mkdir(BIN);
            }
            files.write(path, program.script());
        } catch (ShellError e) {
            throw new ShellError("pkg: " + path + ": " + e.getMessage());
        }
        return path;
    }

    public static void remove(Host host, String name) {
        String error = host.unpublish(name);
        if (error != null) {
            throw new ShellError("pkg: " + error);
        }
    }
}
