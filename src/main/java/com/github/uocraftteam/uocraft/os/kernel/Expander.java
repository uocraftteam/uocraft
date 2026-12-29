package com.github.uocraftteam.uocraft.os.kernel;

import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.ShellError;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.github.uocraftteam.uocraft.os.shell.Arithmetic;
import com.github.uocraftteam.uocraft.os.shell.Word;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Turns words into the strings a command receives: variables, substitutions, splitting and globbing. */
final class Expander extends Frame {
    /** A word to expand. One that is not split always gives exactly one string. */
    record Item(Word word, boolean split, boolean pattern) {
        Item(Word word, boolean split) {
            this(word, split, false);
        }
    }

    private final List<Item> items;
    private final Consumer<List<List<String>>> receiver;
    private final List<List<String>> results = new ArrayList<>();
    private int item;
    private int part;
    private List<String> fields = new ArrayList<>();
    private final StringBuilder field = new StringBuilder();
    /** The field as a glob pattern, with what was quoted escaped. */
    private final StringBuilder pattern = new StringBuilder();
    private boolean started;
    private boolean wildcard;
    private int total;
    /** What the child frame we are waiting for produced. */
    private @Nullable String childResult;
    private boolean waiting;
    private @Nullable Capture capture;

    Expander(ShellState state, Io io, List<Item> items, Consumer<List<List<String>>> receiver) {
        super(state, io);
        this.items = items;
        this.receiver = receiver;
    }

    /** The output of a command substitution. */
    private static final class Capture implements Output {
        private final StringBuilder text = new StringBuilder();

        @Override
        public void write(String more) {
            if (text.length() + more.length() > Limits.MAX_WORD) {
                throw new ShellError("sh: command substitution: output too large");
            }
            text.append(more);
        }

        private String result() {
            int end = text.length();
            while (end > 0 && text.charAt(end - 1) == '\n') {
                end--;
            }
            return text.substring(0, end);
        }
    }

    @Override
    int step(Kernel kernel, Task task) {
        if (item == items.size()) {
            task.finish(state.status);
            receiver.accept(results);
            return 1;
        }
        Item current = items.get(item);
        List<Word.Part> parts = current.word().parts();
        if (part == parts.size()) {
            if (current.split()) {
                endField(kernel);
            } else {
                // For "case", what was quoted stays escaped in the pattern
                fields.add(current.pattern() ? pattern.toString() : field.toString());
                reset();
            }
            results.add(fields);
            fields = new ArrayList<>();
            item++;
            part = 0;
            return 1;
        }
        switch (parts.get(part)) {
            case Word.Text(String text, boolean quoted) -> {
                if (part == 0 && !quoted && (text.equals("~") && parts.size() == 1 || text.startsWith("~/"))) {
                    literal(FileSystem.HOME, true);
                    literal(text.substring(1), false);
                } else {
                    literal(text, quoted);
                }
            }
            case Word.Variable variable -> {
                if (waiting) {
                    waiting = false;
                    value(childResult, variable.quoted(), current.split(), kernel);
                } else if (variable.name().equals("@") && variable.quoted() && current.split()) {
                    for (int i = 0; i < state.parameters.size(); i++) {
                        if (i > 0) {
                            endField(kernel);
                        }
                        literal(state.parameters.get(i), true);
                    }
                } else {
                    String value = lookup(kernel, task, variable.name());
                    if (variable.fallback() != null && (value == null || value.isEmpty())) {
                        expandChild(task, variable.fallback());
                        return 1;
                    }
                    value(value == null ? "" : value, variable.quoted(), current.split(), kernel);
                }
            }
            case Word.Substitution substitution -> {
                if (capture == null) {
                    capture = new Capture();
                    task.push(new SubshellFrame(state, io.withOut(capture), substitution.script()));
                    return 2;
                }
                String result = capture.result();
                capture = null;
                value(result, substitution.quoted(), current.split(), kernel);
            }
            case Word.Arithmetic arithmetic -> {
                if (!waiting) {
                    expandChild(task, arithmetic.expression());
                    return 1;
                }
                waiting = false;
                long result = Arithmetic.evaluate(childResult, name -> {
                    String value = lookup(kernel, task, name);
                    return value == null ? "" : value;
                });
                value(Long.toString(result), arithmetic.quoted(), current.split(), kernel);
            }
        }
        part++;
        return 1;
    }

    private void expandChild(Task task, Word word) {
        waiting = true;
        task.push(new Expander(state, io, List.of(new Item(word, false)), result -> childResult = result.getFirst().getFirst()));
    }

    private @Nullable String lookup(Kernel kernel, Task task, String name) {
        return switch (name) {
            case "?" -> Integer.toString(state.status);
            case "#" -> Integer.toString(state.parameters.size());
            case "$" -> Integer.toString(task.process.pid);
            case "!" -> Integer.toString(state.lastBackground);
            case "@", "*" -> String.join(" ", state.parameters);
            case "0" -> state.scriptName;
            case "HOME" -> FileSystem.HOME;
            case "PWD" -> state.cwd;
            case "HOSTNAME" -> kernel.host().hostname();
            default -> {
                if (name.length() == 1 && Character.isDigit(name.charAt(0))) {
                    int index = name.charAt(0) - '1';
                    yield index < state.parameters.size() ? state.parameters.get(index) : "";
                }
                yield state.variable(name);
            }
        };
    }

    private void add(char c, boolean quoted) {
        if (++total > Limits.MAX_EXPANSION) {
            throw new ShellError("sh: argument list too long");
        }
        field.append(c);
        if (quoted && (c == '*' || c == '?' || c == '\\')) {
            pattern.append('\\');
        } else if (c == '*' || c == '?') {
            wildcard = true;
        }
        pattern.append(c);
    }

    private void literal(String text, boolean quoted) {
        for (int i = 0; i < text.length(); i++) {
            add(text.charAt(i), quoted);
        }
        started = true;
    }

    /** The result of an expansion: split into fields unless it was quoted. */
    private void value(String text, boolean quoted, boolean split, Kernel kernel) {
        if (quoted || !split) {
            literal(text, quoted || !items.get(item).pattern());
            return;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n') {
                endField(kernel);
            } else {
                add(c, false);
                started = true;
            }
        }
    }

    private void endField(Kernel kernel) {
        if (started) {
            List<String> matches = wildcard ? Glob.expand(kernel.files(), state.cwd, pattern.toString()) : List.of();
            if (matches.isEmpty()) {
                fields.add(field.toString());
            } else {
                fields.addAll(matches);
            }
            if (fields.size() > Limits.MAX_ARGS) {
                throw new ShellError("sh: argument list too long");
            }
        }
        reset();
    }

    private void reset() {
        field.setLength(0);
        pattern.setLength(0);
        started = false;
        wildcard = false;
    }
}
