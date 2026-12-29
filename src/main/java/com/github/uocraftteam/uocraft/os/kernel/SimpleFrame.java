package com.github.uocraftteam.uocraft.os.kernel;

import com.github.uocraftteam.uocraft.os.ShellError;
import com.github.uocraftteam.uocraft.os.command.Command;
import com.github.uocraftteam.uocraft.os.command.Commands;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.github.uocraftteam.uocraft.os.shell.Node;
import com.github.uocraftteam.uocraft.os.shell.ParseException;
import com.github.uocraftteam.uocraft.os.shell.Parser;
import com.github.uocraftteam.uocraft.os.shell.Word;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A command with its assignments, arguments and redirections. */
final class SimpleFrame extends Frame {
    private final Node.Simple node;
    private @Nullable List<List<String>> words;
    private boolean expanding;
    private boolean running;
    private final Map<String, @Nullable String> saved = new HashMap<>();

    SimpleFrame(ShellState state, Io io, Node.Simple node) {
        super(state, io);
        this.node = node;
    }

    private void restore() {
        saved.forEach((name, value) -> {
            if (value == null) {
                state.unset(name);
            } else {
                state.set(name, value);
            }
        });
        saved.clear();
    }

    @Override
    void abort(Task task) {
        restore();
    }

    @Override
    int step(Kernel kernel, Task task) {
        if (running) {
            restore();
            task.finish(state.status);
            return 1;
        }
        if (!expanding) {
            expanding = true;
            List<Expander.Item> items = new ArrayList<>();
            node.words().forEach(word -> items.add(new Expander.Item(word, true)));
            node.assigns().forEach(assign -> items.add(new Expander.Item(assign.value(), false)));
            items.addAll(Redirects.words(node.redirects()));
            task.push(new Expander(state, io, items, results -> words = results));
            return 1;
        }
        running = true;

        int count = node.words().size();
        int assigns = node.assigns().size();
        List<String> argv = words.subList(0, count).stream().flatMap(List::stream).toList();
        Io streams = Redirects.apply(kernel, state, io, node.redirects(), words.subList(count + assigns, words.size()));
        if (streams == null) {
            task.finish(1);
            return 2;
        }
        for (int i = 0; i < assigns; i++) {
            String name = node.assigns().get(i).name();
            if (!argv.isEmpty()) {
                saved.putIfAbsent(name, state.variable(name)); // Only for the duration of the command
            }
            state.set(name, words.get(count + i).getFirst());
        }
        if (argv.isEmpty()) {
            // An assignment alone succeeds, unless a substitution in it said otherwise
            boolean substitution = node.assigns().stream().anyMatch(assign -> assign.value().parts().stream()
                    .anyMatch(part -> part instanceof Word.Substitution));
            state.status = substitution ? state.status : 0;
            return 1;
        }
        run(kernel, task, argv, streams);
        return 3;
    }

    private void run(Kernel kernel, Task task, List<String> argv, Io streams) {
        String name = argv.getFirst();
        List<String> arguments = argv.subList(1, argv.size());
        try {
            Node function = state.function(name);
            if (function != null) {
                task.push(new Frames.FunctionFrame(state, streams, function, arguments));
                return;
            }
            switch (name) {
                case "return" -> returnFrom(task, arguments.isEmpty() ? state.status : number(name, arguments.getFirst()));
                case "local" -> local(task, arguments);
                case "exit" -> kernel.exit(task, arguments.isEmpty() ? state.status : number(name, arguments.getFirst()));
                case "break", "continue" -> loop(task, name.equals("break"), arguments.isEmpty() ? 1 : number(name, arguments.getFirst()));
                case "source", "." -> {
                    if (arguments.isEmpty()) {
                        throw new ShellError(name + ": filename argument required");
                    }
                    task.push(Frames.of(parse(kernel, task, arguments.getFirst()), state, streams));
                }
                case "sh" -> {
                    if (arguments.isEmpty()) {
                        throw new ShellError("sh: usage: sh file [arguments]");
                    }
                    script(kernel, task, arguments.getFirst(), arguments.subList(1, arguments.size()), streams);
                }
                default -> {
                    if (name.indexOf('/') >= 0 || name.endsWith(".sh") && kernel.files().isFile(FileSystem.resolve(state.cwd, name))) {
                        script(kernel, task, name, arguments, streams);
                        return;
                    }
                    Command command = Commands.create(name);
                    String installed = command == null ? search(kernel, name) : null;
                    if (installed != null) {
                        script(kernel, task, installed, arguments, streams);
                    } else if (command == null) {
                        streams.err().write("sh: " + name + ": command not found\n");
                        state.status = 127;
                    } else {
                        task.push(new CommandFrame(state, streams, command, argv));
                    }
                }
            }
        } catch (ShellError e) {
            streams.err().write(e.getMessage() + "\n");
            state.status = 1;
        }
    }

    private static int number(String command, String text) {
        try {
            return Integer.parseInt(text) & 255;
        } catch (NumberFormatException e) {
            throw new ShellError(command + ": " + text + ": numeric argument required");
        }
    }

    /** A script of that name in one of the folders of {@code PATH}. */
    private @Nullable String search(Kernel kernel, String name) {
        String path = state.variable("PATH");
        if (path == null || !name.matches("[A-Za-z0-9._+-]+")) {
            return null;
        }
        for (String directory : path.split(":", 8)) {
            if (directory.startsWith("/")) {
                for (String candidate : new String[]{directory + "/" + name, directory + "/" + name + ".sh"}) {
                    if (kernel.files().isFile(FileSystem.resolve("/", candidate))) {
                        return candidate;
                    }
                }
            }
        }
        return null;
    }

    private static Frames.@Nullable FunctionFrame function(Task task) {
        for (Frame frame : task.stack) {
            if (frame instanceof Frames.FunctionFrame function) {
                return function;
            }
            if (frame instanceof SubshellFrame) {
                return null;
            }
        }
        return null;
    }

    private void returnFrom(Task task, int status) {
        Frames.FunctionFrame function = function(task);
        if (function == null) {
            throw new ShellError("return: can only 'return' from a function");
        }
        while (task.stack.peek() != function) {
            task.stack.pop().abort(task);
        }
        function.returned = status;
    }

    private void local(Task task, List<String> arguments) {
        Frames.FunctionFrame function = function(task);
        if (function == null) {
            throw new ShellError("local: can only be used in a function");
        }
        for (String argument : arguments) {
            int equals = argument.indexOf('=');
            String name = equals < 0 ? argument : argument.substring(0, equals);
            if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                throw new ShellError("local: '" + name + "': not a valid identifier");
            }
            function.local(name);
            state.set(name, equals < 0 ? "" : argument.substring(equals + 1));
        }
        state.status = 0;
    }

    /** {@code break} and {@code continue}. */
    private void loop(Task task, boolean breaking, int levels) {
        int loops = (int) task.stack.stream().takeWhile(frame -> !(frame instanceof SubshellFrame || frame instanceof Frames.FunctionFrame))
                .filter(frame -> frame instanceof Frames.LoopFrame).count();
        if (loops == 0) {
            return;
        }
        int left = Math.clamp(levels, 1, loops);
        state.status = 0;
        while (true) {
            Frame top = task.stack.peek();
            if (top instanceof Frames.LoopFrame loop && --left == 0) {
                if (breaking) {
                    task.finish(0);
                } else {
                    loop.restart();
                }
                return;
            }
            task.stack.pop().abort(task);
        }
    }

    private Node parse(Kernel kernel, Task task, String file) {
        String source;
        try {
            source = kernel.files().read(FileSystem.resolve(state.cwd, file));
        } catch (ShellError e) {
            throw new ShellError("sh: " + file + ": " + e.getMessage());
        }
        task.charge(source.length() / 64);
        try {
            return Parser.parse(source);
        } catch (ParseException e) {
            throw new ShellError("sh: " + file + ": line " + e.line() + ": " + e.getMessage());
        }
    }

    private void script(Kernel kernel, Task task, String file, List<String> arguments, Io streams) {
        Node script = parse(kernel, task, file);
        if (task.process.background && task.stack.size() == 1) {
            // "script &" is already a process of its own
            task.push(new SubshellFrame(state, streams, script, state.forScript(file, arguments)));
            return;
        }
        String command = String.join(" ", "sh", file, String.join(" ", arguments)).strip();
        Proc child = kernel.spawn(task.process, command, false, script, state.forScript(file, arguments), streams);
        task.push(new WaitFrame(state, streams, child));
    }

    /** Waits for a script running in the foreground. */
    private static final class WaitFrame extends Frame {
        private final Proc child;

        WaitFrame(ShellState state, Io io, Proc child) {
            super(state, io);
            this.child = child;
        }

        @Override
        int step(Kernel kernel, Task task) {
            if (child.exit == null) {
                return BLOCKED;
            }
            task.finish(child.exit);
            return 1;
        }

        @Override
        void abort(Task task) {
            // Whoever aborts the parent kills the children too
        }
    }
}
