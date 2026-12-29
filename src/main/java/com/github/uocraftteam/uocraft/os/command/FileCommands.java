package com.github.uocraftteam.uocraft.os.command;

import com.github.uocraftteam.uocraft.os.ShellError;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.github.uocraftteam.uocraft.os.kernel.Glob;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class FileCommands {
    private FileCommands() {
    }

    static void register() {
        Commands.add("pwd", context -> {
            context.print(context.state().cwd);
            return 0;
        });
        Commands.add("cd", FileCommands::cd);
        Commands.add("ls", FileCommands::ls);
        Commands.add("mkdir", context -> {
            Options options = Options.of(context, "p");
            return each(context, options.operands(), operand -> {
                String path = context.path(operand);
                if (!options.has('p')) {
                    context.files().mkdir(path);
                    return;
                }
                StringBuilder parent = new StringBuilder();
                for (String part : path.substring(1).split("/")) {
                    parent.append('/').append(part);
                    if (!context.files().isDirectory(parent.toString())) {
                        context.files().mkdir(parent.toString());
                    }
                }
            });
        });
        Commands.add("rmdir", context -> each(context, Options.of(context, "").operands(), operand -> {
            String path = context.path(operand);
            if (context.files().isFile(path)) {
                throw new ShellError("Not a directory");
            }
            context.files().remove(path);
        }));
        Commands.add("touch", context -> each(context, Options.of(context, "").operands(), operand -> {
            String path = context.path(operand);
            if (!context.files().exists(path)) {
                context.files().write(path, "");
            }
        }));
        Commands.add("rm", context -> {
            Options options = Options.of(context, "rf");
            return each(context, options.operands(), operand -> {
                String path = context.path(operand);
                if (!context.files().exists(path)) {
                    if (!options.has('f')) {
                        throw new ShellError("No such file or directory");
                    }
                } else if (context.files().isDirectory(path)) {
                    if (!options.has('r')) {
                        throw new ShellError("Is a directory");
                    }
                    removeTree(context.files(), path);
                } else {
                    context.files().remove(path);
                }
            });
        });
        Commands.add("find", FileCommands::find);
        Commands.add("cp", context -> transfer(context, false));
        Commands.add("mv", context -> transfer(context, true));
    }

    /** Runs the action on every operand, reporting each failure and going on. */
    private static int each(Context context, List<String> operands, Consumer<String> action) {
        if (operands.isEmpty()) {
            context.error("missing operand");
            return 1;
        }
        int status = 0;
        for (String operand : operands) {
            try {
                action.accept(operand);
            } catch (ShellError e) {
                context.error(operand + ": " + e.getMessage());
                status = 1;
            }
        }
        return status;
    }

    private static int find(Context context) {
        List<String> arguments = new ArrayList<>(context.arguments());
        String start = !arguments.isEmpty() && !arguments.getFirst().startsWith("-") ? arguments.removeFirst() : ".";
        String pattern = null;
        if (arguments.size() == 2 && arguments.getFirst().equals("-name")) {
            pattern = arguments.getLast();
        } else if (!arguments.isEmpty()) {
            context.error("usage: find [dir] [-name pattern]");
            return 1;
        }
        String path = context.path(start);
        if (!context.files().exists(path)) {
            context.error(start + ": No such file or directory");
            return 1;
        }
        find(context, path, start, pattern);
        return 0;
    }

    /** The disk is small and its depth bounded, so this is done in one step. */
    private static void find(Context context, String path, String shown, @Nullable String pattern) {
        context.task().charge(1);
        if (pattern == null || Glob.matches(pattern, FileSystem.name(path))) {
            context.print(shown);
        }
        if (context.files().isDirectory(path)) {
            for (String name : context.files().list(path)) {
                find(context, (path.equals("/") ? "" : path) + "/" + name,
                        (shown.endsWith("/") ? shown : shown + "/") + name, pattern);
            }
        }
    }

    private static int cd(Context context) {
        String target = context.arguments().isEmpty() ? "~" : context.arguments().getFirst();
        try {
            String path = context.path(target);
            if (!context.files().isDirectory(path)) {
                context.error(target + ": " + (context.files().exists(path) ? "Not a directory" : "No such file or directory"));
                return 1;
            }
            context.state().cwd = path;
            context.kernel().changed();
            return 0;
        } catch (ShellError e) {
            context.error(target + ": " + e.getMessage());
            return 1;
        }
    }

    private static int ls(Context context) {
        Options options = Options.of(context, "al1");
        List<String> operands = options.operands().isEmpty() ? List.of(".") : options.operands();
        FileSystem files = context.files();
        int status = 0;
        for (String operand : operands) {
            try {
                String path = context.path(operand);
                if (files.isFile(path)) {
                    context.print(options.has('l') ? line(files, path, operand) : operand);
                    continue;
                }
                List<String> names = new ArrayList<>(files.list(path));
                if (!options.has('a')) {
                    names.removeIf(name -> name.startsWith("."));
                }
                if (operands.size() > 1) {
                    context.print(operand + ":");
                }
                String prefix = path.equals("/") ? "/" : path + "/";
                if (options.has('l')) {
                    names.forEach(name -> context.print(line(files, prefix + name, name)));
                } else {
                    // One per line for pipes, as the real one does; in a row on screen
                    StringBuilder row = new StringBuilder();
                    for (String name : names) {
                        String entry = files.isDirectory(prefix + name) ? name + "/" : name;
                        if (options.has('1') || !(context.io().out() instanceof com.github.uocraftteam.uocraft.os.kernel.Terminal)) {
                            context.print(name);
                        } else {
                            row.append(entry).append("  ");
                        }
                    }
                    if (!row.isEmpty()) {
                        context.print(row.toString().stripTrailing());
                    }
                }
            } catch (ShellError e) {
                context.error("cannot access '" + operand + "': " + e.getMessage());
                status = 2;
            }
        }
        return status;
    }

    private static String line(FileSystem files, String path, String name) {
        boolean directory = files.isDirectory(path);
        String mode = (directory ? "d" : "-") + (FileSystem.isReadOnly(path) ? "r-" : "rw");
        String owner = FileSystem.isReadOnly(path) ? "root   " : "student";
        return String.format("%s %s %5d %s", mode, owner, directory ? 0 : files.read(path).length(), name);
    }

    private static void removeTree(FileSystem files, String path) {
        if (files.isDirectory(path)) {
            String prefix = path.equals("/") ? "/" : path + "/";
            files.list(path).forEach(name -> removeTree(files, prefix + name));
        }
        files.remove(path);
    }

    private static void copyTree(FileSystem files, String from, String to) {
        if (!files.isDirectory(from)) {
            files.write(to, files.read(from));
            return;
        }
        if (!files.isDirectory(to)) {
            files.mkdir(to);
        }
        files.list(from).forEach(name -> copyTree(files, from + "/" + name, to + "/" + name));
    }

    private static int transfer(Context context, boolean move) {
        Options options = Options.of(context, "r");
        List<String> operands = options.operands();
        if (operands.size() < 2) {
            context.error("missing file operand");
            return 1;
        }
        FileSystem files = context.files();
        String last = operands.getLast();
        String destination = context.path(last);
        if (operands.size() > 2 && !files.isDirectory(destination)) {
            context.error("target '" + last + "' is not a directory");
            return 1;
        }
        return each(context, operands.subList(0, operands.size() - 1), operand -> {
            String from = context.path(operand);
            String to = files.isDirectory(destination) && files.exists(from)
                    ? (destination.equals("/") ? "" : destination) + "/" + FileSystem.name(from)
                    : destination;
            transfer(files, from, to, move, options.has('r'));
        });
    }

    /** Copies or moves one file or directory to exactly that path. */
    public static void transfer(FileSystem files, String from, String to, boolean move, boolean recursive) {
        if (!files.exists(from)) {
            throw new ShellError("No such file or directory");
        }
        if (to.equals(from) || to.startsWith(from + "/")) {
            throw new ShellError("Cannot " + (move ? "move" : "copy") + " into itself");
        }
        if (files.isDirectory(from) && !move && !recursive) {
            throw new ShellError("-r not specified; omitting directory");
        }
        if (move && FileSystem.isReadOnly(from)) {
            throw new ShellError("Read-only file system");
        }
        if (move && files.isFile(from) && !files.exists(to)) {
            // Removed first, or a full disk would not allow renaming
            String content = files.read(from);
            files.remove(from);
            try {
                files.write(to, content);
            } catch (ShellError e) {
                files.write(from, content);
                throw e;
            }
            return;
        }
        copyTree(files, from, to);
        if (move) {
            removeTree(files, from);
        }
    }
}
