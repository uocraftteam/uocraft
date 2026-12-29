package com.github.uocraftteam.uocraft.os.command;

import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.ShellError;
import com.github.uocraftteam.uocraft.os.kernel.Input;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

final class TextCommands {
    private TextCommands() {
    }

    static void register() {
        Commands.add("echo", context -> {
            List<String> words = context.arguments();
            boolean newline = words.isEmpty() || !words.getFirst().equals("-n");
            String text = String.join(" ", newline ? words : words.subList(1, words.size()));
            context.io().out().write(newline ? text + "\n" : text);
            return 0;
        });
        Commands.stateful("cat", () -> new Filter("", 0) {
            @Override
            void line(Context context, String line) {
                context.print(line);
            }
        });
        Commands.stateful("grep", Grep::new);
        Commands.stateful("wc", WordCount::new);
        Commands.stateful("head", () -> new Head());
        Commands.stateful("tail", () -> new Tail());
        Commands.stateful("seq", Sequence::new);
        Commands.stateful("sort", Sort::new);
        Commands.stateful("uniq", Unique::new);
        Commands.stateful("cut", Cut::new);
        Commands.stateful("tr", Translate::new);
    }

    /** A command that goes through its files, or its input, one line at a time. */
    private abstract static class Filter implements Command {
        /** Lines handled in one step. */
        private static final int BATCH = 8;
        private final String allowed;
        private final int leading;
        protected @Nullable Options options;
        private @Nullable Input input;
        private int status;

        Filter(String allowed, int leading) {
            this.allowed = allowed;
            this.leading = leading;
        }

        /** @return the flags; by default the standard ones */
        Options parse(Context context) {
            return Options.of(context, allowed);
        }

        abstract void line(Context context, String line);

        /** Whether there is no need to read more. */
        boolean satisfied() {
            return false;
        }

        int end(Context context) {
            return 0;
        }

        private Input open(Context context) {
            options = parse(context);
            List<String> files = options.operands();
            if (files.size() <= leading) {
                return context.io().in();
            }
            StringBuilder text = new StringBuilder();
            for (String file : files.subList(leading, files.size())) {
                try {
                    String content = context.files().read(context.path(file));
                    if (text.length() + content.length() > Limits.MAX_FILE_SIZE * 4) {
                        throw new ShellError("File too large");
                    }
                    text.append(content);
                    if (!content.isEmpty() && !content.endsWith("\n")) {
                        text.append('\n');
                    }
                } catch (ShellError e) {
                    context.error(file + ": " + e.getMessage());
                    status = 1;
                }
            }
            context.task().charge(text.length() / 256);
            return Input.of(text.toString());
        }

        @Override
        public int step(Context context) {
            if (input == null) {
                input = open(context);
            }
            for (int i = 0; i < BATCH && !context.io().out().full(); i++) {
                String line = satisfied() ? Input.END : input.readLine();
                if (line == Input.WAIT) {
                    return i == 0 ? WAIT : AGAIN;
                }
                if (line == Input.END) {
                    int result = end(context);
                    return status != 0 ? status : result;
                }
                context.task().charge(line.length() / 256);
                line(context, line);
            }
            return AGAIN;
        }
    }

    /** Matches plain text, with {@code ^} and {@code $}: no regular expressions, which can take forever. */
    private static final class Grep extends Filter {
        private String needle = "";
        private boolean atStart;
        private boolean atEnd;
        private int matches;
        private int number;

        Grep() {
            super("vinc", 1);
        }

        @Override
        Options parse(Context context) {
            Options parsed = super.parse(context);
            if (parsed.operands().isEmpty()) {
                throw new ShellError("usage: grep [-vinc] pattern [file...]");
            }
            needle = parsed.operands().getFirst();
            atStart = needle.startsWith("^");
            if (atStart) {
                needle = needle.substring(1);
            }
            atEnd = needle.endsWith("$");
            if (atEnd) {
                needle = needle.substring(0, needle.length() - 1);
            }
            if (parsed.has('i')) {
                needle = needle.toLowerCase(java.util.Locale.ROOT);
            }
            return parsed;
        }

        @Override
        void line(Context context, String line) {
            number++;
            String text = options.has('i') ? line.toLowerCase(java.util.Locale.ROOT) : line;
            boolean match = atStart && atEnd ? text.equals(needle)
                    : atStart ? text.startsWith(needle)
                    : atEnd ? text.endsWith(needle)
                    : text.contains(needle);
            if (match == options.has('v')) {
                return;
            }
            matches++;
            if (!options.has('c')) {
                context.print(options.has('n') ? number + ":" + line : line);
            }
        }

        @Override
        int end(Context context) {
            if (options.has('c')) {
                context.print(Integer.toString(matches));
            }
            return matches > 0 ? 0 : 1;
        }
    }

    private static final class WordCount extends Filter {
        private int lines;
        private int words;
        private int characters;

        WordCount() {
            super("lwc", 0);
        }

        @Override
        void line(Context context, String line) {
            lines++;
            characters += line.length() + 1;
            String trimmed = line.strip();
            words += trimmed.isEmpty() ? 0 : trimmed.split("\\s+").length;
        }

        @Override
        int end(Context context) {
            List<String> counts = new ArrayList<>();
            boolean all = options.flags().isEmpty();
            if (all || options.has('l')) {
                counts.add(Integer.toString(lines));
            }
            if (all || options.has('w')) {
                counts.add(Integer.toString(words));
            }
            if (all || options.has('c')) {
                counts.add(Integer.toString(characters));
            }
            context.print(String.join(" ", counts));
            return 0;
        }
    }

    /** {@code head} and {@code tail} take {@code -n N} or {@code -N}. */
    private abstract static class Counted extends Filter {
        protected int count = 10;

        Counted() {
            super("", 0);
        }

        @Override
        Options parse(Context context) {
            List<String> arguments = new ArrayList<>(context.arguments());
            if (!arguments.isEmpty() && arguments.getFirst().startsWith("-")) {
                String first = arguments.removeFirst();
                String value = first.equals("-n") ? arguments.isEmpty() ? "" : arguments.removeFirst()
                        : first.startsWith("-n") ? first.substring(2) : first.substring(1);
                try {
                    count = Math.clamp(Integer.parseInt(value), 0, 1000);
                } catch (NumberFormatException e) {
                    throw new ShellError(context.name() + ": invalid number of lines: '" + value + "'");
                }
            }
            return new Options("", arguments);
        }
    }

    private static final class Head extends Counted {
        private int seen;

        @Override
        boolean satisfied() {
            return seen >= count;
        }

        @Override
        void line(Context context, String line) {
            seen++;
            context.print(line);
        }
    }

    private static final class Tail extends Counted {
        private final Deque<String> last = new ArrayDeque<>();
        private int size;

        @Override
        void line(Context context, String line) {
            last.add(line);
            size += line.length();
            while (last.size() > count || size > Limits.MAX_FILE_SIZE) {
                size -= last.removeFirst().length();
            }
        }

        @Override
        int end(Context context) {
            last.forEach(context::print);
            return 0;
        }
    }

    private static final class Sort extends Filter {
        /** Lines kept to be sorted. */
        private static final int MAX_LINES = 2048;
        private final List<String> lines = new ArrayList<>();
        private int size;
        private int printed;

        Sort() {
            super("rnu", 0);
        }

        @Override
        void line(Context context, String line) {
            size += line.length();
            if (lines.size() >= MAX_LINES || size > Limits.MAX_FILE_SIZE * 4) {
                throw new ShellError("sort: input too large");
            }
            lines.add(line);
        }

        private static double number(String line) {
            String text = line.strip();
            int end = 0;
            while (end < text.length() && (Character.isDigit(text.charAt(end)) || end == 0 && text.charAt(end) == '-')) {
                end++;
            }
            try {
                return Double.parseDouble(text.substring(0, end));
            } catch (NumberFormatException e) {
                return 0;
            }
        }

        @Override
        int end(Context context) {
            if (printed == 0) {
                Comparator<String> order = options.has('n')
                        ? Comparator.<String>comparingDouble(Sort::number).thenComparing(Comparator.naturalOrder())
                        : Comparator.naturalOrder();
                lines.sort(options.has('r') ? order.reversed() : order);
                context.task().charge(size / 64);
                if (options.has('u')) {
                    List<String> distinct = lines.stream().distinct().toList();
                    lines.clear();
                    lines.addAll(distinct);
                }
            }
            lines.forEach(context::print);
            printed++;
            return 0;
        }
    }

    private static final class Unique extends Filter {
        private @Nullable String previous;
        private int count;

        Unique() {
            super("c", 0);
        }

        @Override
        void line(Context context, String line) {
            if (line.equals(previous)) {
                count++;
                return;
            }
            flush(context);
            previous = line;
            count = 1;
        }

        private void flush(Context context) {
            if (previous != null) {
                context.print(options.has('c') ? count + " " + previous : previous);
            }
        }

        @Override
        int end(Context context) {
            flush(context);
            return 0;
        }
    }

    /** {@code cut -f N [-d c]} or {@code cut -c N[-M]}. */
    private static final class Cut extends Filter {
        private char delimiter = '\t';
        private int field;
        private int from;
        private int to;

        Cut() {
            super("", 0);
        }

        @Override
        Options parse(Context context) {
            List<String> arguments = new ArrayList<>(context.arguments());
            while (!arguments.isEmpty() && arguments.getFirst().length() >= 2 && arguments.getFirst().startsWith("-")) {
                String flag = arguments.removeFirst();
                String value = flag.length() > 2 ? flag.substring(2) : arguments.isEmpty() ? "" : arguments.removeFirst();
                try {
                    switch (flag.charAt(1)) {
                        case 'd' -> {
                            if (value.length() != 1) {
                                throw new ShellError("cut: the delimiter must be one character");
                            }
                            delimiter = value.charAt(0);
                        }
                        case 'f' -> field = Integer.parseInt(value);
                        case 'c' -> {
                            int dash = value.indexOf('-');
                            from = Integer.parseInt(dash < 0 ? value : value.substring(0, dash));
                            to = dash < 0 ? from : dash == value.length() - 1 ? Integer.MAX_VALUE
                                    : Integer.parseInt(value.substring(dash + 1));
                        }
                        default -> throw new ShellError("cut: invalid option");
                    }
                } catch (NumberFormatException e) {
                    throw new ShellError("cut: invalid number: '" + value + "'");
                }
            }
            if (field < 1 && from < 1) {
                throw new ShellError("usage: cut -f N [-d c] | cut -c N-M");
            }
            return new Options("", arguments);
        }

        @Override
        void line(Context context, String line) {
            if (from > 0) {
                int start = Math.min(from - 1, line.length());
                context.print(line.substring(start, Math.clamp(to, start, line.length())));
                return;
            }
            if (line.indexOf(delimiter) < 0) {
                context.print(line);
                return;
            }
            int start = 0;
            for (int i = 1; i < field; i++) {
                int next = line.indexOf(delimiter, start);
                if (next < 0) {
                    context.print("");
                    return;
                }
                start = next + 1;
            }
            int end = line.indexOf(delimiter, start);
            context.print(line.substring(start, end < 0 ? line.length() : end));
        }
    }

    /** {@code tr set1 set2} or {@code tr -d set1}. */
    private static final class Translate extends Filter {
        private String from = "";
        private String to = "";

        Translate() {
            super("d", 0);
        }

        private static String expand(String set) {
            StringBuilder expanded = new StringBuilder();
            for (int i = 0; i < set.length() && expanded.length() < 256; i++) {
                if (i + 2 < set.length() && set.charAt(i + 1) == '-') {
                    for (int c = set.charAt(i); c <= set.charAt(i + 2) && expanded.length() < 256; c++) {
                        expanded.append((char) c);
                    }
                    i += 2;
                } else {
                    expanded.append(set.charAt(i));
                }
            }
            return expanded.toString();
        }

        @Override
        Options parse(Context context) {
            Options parsed = super.parse(context);
            if (parsed.operands().size() != (parsed.has('d') ? 1 : 2)) {
                throw new ShellError("usage: tr [-d] set1 [set2]");
            }
            from = expand(parsed.operands().getFirst());
            to = parsed.has('d') ? "" : expand(parsed.operands().getLast());
            if (!parsed.has('d') && to.isEmpty()) {
                throw new ShellError("tr: the second set is empty");
            }
            return new Options(parsed.flags(), new ArrayList<>());
        }

        @Override
        void line(Context context, String line) {
            StringBuilder result = new StringBuilder(line.length());
            for (int i = 0; i < line.length(); i++) {
                int index = from.indexOf(line.charAt(i));
                if (index < 0) {
                    result.append(line.charAt(i));
                } else if (!options.has('d')) {
                    result.append(to.charAt(Math.min(index, to.length() - 1)));
                }
            }
            context.print(result.toString());
        }
    }

    private static final class Sequence implements Command {
        private long next;
        private long last;
        private boolean started;

        @Override
        public int step(Context context) {
            if (!started) {
                List<String> arguments = context.arguments();
                try {
                    if (arguments.isEmpty() || arguments.size() > 2) {
                        throw new NumberFormatException();
                    }
                    next = arguments.size() == 2 ? Long.parseLong(arguments.getFirst()) : 1;
                    last = Long.parseLong(arguments.getLast());
                } catch (NumberFormatException e) {
                    context.error("usage: seq [first] last");
                    return 1;
                }
                started = true;
            }
            if (next > last) {
                return 0;
            }
            context.print(Long.toString(next++));
            return AGAIN;
        }
    }
}
