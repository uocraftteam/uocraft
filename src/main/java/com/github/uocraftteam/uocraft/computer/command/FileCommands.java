package com.github.uocraftteam.uocraft.computer.command;

import com.github.uocraftteam.uocraft.computer.ShellError;
import com.github.uocraftteam.uocraft.computer.UserFiles;
import com.github.uocraftteam.uocraft.computer.VirtualFileSystem;
import com.github.uocraftteam.uocraft.computer.kernel.Terminal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

final class FileCommands {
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
            return each(context, options.operands(), "cannot create directory",
                    operand -> context.files().mkdir(context.path(operand), options.has('p')));
        });
        Commands.add("rmdir", context -> each(context, Options.of(context, "").operands(), "failed to remove", operand -> {
            String path = context.path(operand);
            if (context.files().isFile(path)) {
                throw new ShellError("Not a directory");
            }
            if (context.files().isDirectory(path) && !context.files().list(path).isEmpty()) {
                throw new ShellError("Directory not empty");
            }
            context.files().remove(path, true);
        }));
        Commands.add("touch", context -> each(context, Options.of(context, "").operands(), "cannot touch", operand -> {
            String path = context.path(operand);
            if (!context.files().exists(path)) {
                context.files().write(path, "");
            }
        }));
        Commands.add("rm", context -> {
            Options options = Options.of(context, "rRf");
            return each(context, options.operands(), "cannot remove", operand -> {
                String path = context.path(operand);
                if (context.files().exists(path) || !options.has('f')) {
                    context.files().remove(path, options.has('r') || options.has('R'));
                }
            });
        });
        Commands.add("cp", context -> transfer(context, false));
        Commands.add("mv", context -> transfer(context, true));
    }

    /** Runs the action on every operand, reporting each failure and going on. */
    private static int each(Context context, List<String> operands, String failure, Consumer<String> action) {
        if (operands.isEmpty()) {
            context.error("missing operand");
            return 1;
        }
        int status = 0;
        for (String operand : operands) {
            try {
                action.accept(operand);
            } catch (ShellError e) {
                context.error(failure + " '" + operand + "': " + e.getMessage());
                status = 1;
            }
        }
        return status;
    }

    private static int cd(Context context) {
        if (context.arguments().size() > 1) {
            context.error("too many arguments");
            return 1;
        }
        String target = context.arguments().isEmpty() ? "~" : context.arguments().getFirst();
        try {
            String path = context.path(target);
            if (!context.files().isDirectory(path)) {
                throw new ShellError(context.files().exists(path) ? "Not a directory" : "No such file or directory");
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
        UserFiles files = context.files();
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
                } else if (options.has('1') || !(context.io().out() instanceof Terminal)) {
                    names.forEach(context::print); // For pipes and $(ls), as the real one does
                } else if (!names.isEmpty()) {
                    context.print(String.join("  ", names.stream()
                            .map(name -> files.isDirectory(prefix + name) ? name + "/" : name).toList()));
                }
            } catch (ShellError e) {
                context.error("cannot access '" + operand + "': " + e.getMessage());
                status = 2;
            }
        }
        return status;
    }

    private static String line(UserFiles files, String path, String name) {
        boolean directory = files.isDirectory(path);
        boolean shared = UserFiles.isShared(path);
        String mode = UserFiles.isReadOnly(path) ? directory ? "dr-xr-xr-x" : "-r--r--r--"
                : shared ? directory ? "drwxrwxrwx" : "-rw-rw-rw-"
                : directory ? "drwxr-xr-x" : "-rw-r--r--";
        return String.format(Locale.ROOT, "%s %-4s %5d  %s", mode, shared ? "user" : "root",
                directory ? 0 : files.read(path).length(), directory ? name + "/" : name);
    }

    private static int transfer(Context context, boolean move) {
        Options options = Options.of(context, move ? "f" : "rR");
        List<String> operands = options.operands();
        if (operands.size() < 2) {
            context.error("missing file operand");
            return 1;
        }
        UserFiles files = context.files();
        String last = operands.getLast();
        String destination = context.path(last);
        if (operands.size() > 2 && !files.isDirectory(destination)) {
            context.error("target '" + last + "' is not a directory");
            return 1;
        }
        return each(context, operands.subList(0, operands.size() - 1), move ? "cannot move" : "cannot copy", operand -> {
            String from = context.path(operand);
            String to = files.isDirectory(destination)
                    ? VirtualFileSystem.normalize(destination, VirtualFileSystem.name(from))
                    : destination;
            if (move) {
                files.move(from, to);
            } else if (files.isDirectory(from) && options.flags().isEmpty()) {
                throw new ShellError("-r not specified; omitting directory");
            } else {
                files.copy(from, to);
            }
        });
    }
}
