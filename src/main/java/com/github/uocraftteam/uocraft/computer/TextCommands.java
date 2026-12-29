package com.github.uocraftteam.uocraft.computer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** The commands that only work on text. Their input is bounded and no regular expression is run on it. */
final class TextCommands {
    static final class Invalid extends Exception {
        Invalid(String message) {
            super(message, null, false, false);
        }
    }

    private TextCommands() {
    }

    static boolean isNumber(String text) {
        return !text.isEmpty() && text.length() <= 6 && text.chars().allMatch(c -> c >= '0' && c <= '9');
    }

    static boolean isPlayerName(String text) {
        return !text.isEmpty() && text.length() <= 32 && text.chars().allMatch(c ->
                c < 128 && (Character.isLetterOrDigit(c) || c == '_' || c == '-'));
    }

    static long words(String text) {
        long words = 0;
        boolean inside = false;
        for (int i = 0; i < text.length(); i++) {
            boolean letter = !Character.isWhitespace(text.charAt(i));
            if (letter && !inside) {
                words++;
            }
            inside = letter;
        }
        return words;
    }

    /** "*" is any text and "?" any character. Takes at most the product of the two lengths. */
    static boolean matches(String pattern, String name) {
        int p = 0;
        int n = 0;
        int star = -1;
        int resume = 0;
        while (n < name.length()) {
            if (p < pattern.length() && (pattern.charAt(p) == '?' || pattern.charAt(p) == name.charAt(n))) {
                p++;
                n++;
            } else if (p < pattern.length() && pattern.charAt(p) == '*') {
                star = p++;
                resume = n;
            } else if (star >= 0) {
                p = star + 1;
                n = ++resume;
            } else {
                return false;
            }
        }
        while (p < pattern.length() && pattern.charAt(p) == '*') {
            p++;
        }
        return p == pattern.length();
    }

    /** The arguments that are not options. */
    static List<String> files(List<String> args) {
        return args.stream().filter(arg -> arg.length() < 2 || arg.charAt(0) != '-').toList();
    }

    private static String flags(List<String> args, String allowed) throws Invalid {
        StringBuilder flags = new StringBuilder();
        for (String arg : args) {
            if (arg.length() > 1 && arg.charAt(0) == '-') {
                for (char flag : arg.substring(1).toCharArray()) {
                    if (allowed.indexOf(flag) < 0) {
                        throw new Invalid("invalid option -- '" + flag + "'");
                    }
                    flags.append(flag);
                }
            }
        }
        return flags.toString();
    }

    private static long leadingNumber(String line) {
        String text = line.strip();
        int end = text.startsWith("-") ? 1 : 0;
        while (end < text.length() && end < 15 && text.charAt(end) >= '0' && text.charAt(end) <= '9') {
            end++;
        }
        return end == 0 || end == 1 && text.charAt(0) == '-' ? 0 : Long.parseLong(text.substring(0, end));
    }

    static void sort(List<String> args, String text, StringBuilder out) throws Invalid {
        String flags = flags(args, "rnu");
        Comparator<String> order = Comparator.naturalOrder();
        if (flags.indexOf('n') >= 0) {
            order = Comparator.comparingLong(TextCommands::leadingNumber).thenComparing(order);
        }
        if (flags.indexOf('r') >= 0) {
            order = order.reversed();
        }
        var lines = text.lines().sorted(order);
        (flags.indexOf('u') >= 0 ? lines.distinct() : lines).forEach(line -> out.append(line).append('\n'));
    }

    static void uniq(List<String> args, String text, StringBuilder out) throws Invalid {
        String flags = flags(args, "cd");
        List<String> lines = text.lines().toList();
        for (int i = 0; i < lines.size(); ) {
            int end = i + 1;
            while (end < lines.size() && lines.get(end).equals(lines.get(i))) {
                end++;
            }
            if (flags.indexOf('d') < 0 || end - i > 1) {
                if (flags.indexOf('c') >= 0) {
                    out.append(end - i).append(' ');
                }
                out.append(lines.get(i)).append('\n');
            }
            i = end;
        }
    }

    /** @param characters whether the positions are characters rather than fields */
    record Cut(boolean characters, char delimiter, boolean[] wanted, List<String> files) {
        void apply(String text, StringBuilder out) {
            text.lines().forEach(line -> {
                if (characters) {
                    for (int i = 0; i < line.length(); i++) {
                        if (wanted[Math.min(i, wanted.length - 1)]) {
                            out.append(line.charAt(i));
                        }
                    }
                } else if (line.indexOf(delimiter) < 0) {
                    out.append(line);
                } else {
                    boolean first = true;
                    int from = 0;
                    for (int field = 0; from <= line.length(); field++) {
                        int end = line.indexOf(delimiter, from);
                        end = end < 0 ? line.length() : end;
                        if (wanted[Math.min(field, wanted.length - 1)]) {
                            out.append(first ? "" : String.valueOf(delimiter)).append(line, from, end);
                            first = false;
                        }
                        from = end + 1;
                    }
                }
                out.append('\n');
            });
        }
    }

    /** Positions up to here can be asked one by one; the last one stands for all the following. */
    private static final int MAX_POSITION = 1000;

    static Cut parseCut(List<String> args) throws Invalid {
        String usage = "usage: cut -d C -f LIST | -c LIST [file...]";
        char delimiter = '\t';
        String list = null;
        boolean characters = false;
        List<String> files = new ArrayList<>();
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            if (arg.startsWith("-d") || arg.startsWith("-f") || arg.startsWith("-c")) {
                String value = arg.length() > 2 ? arg.substring(2) : ++i < args.size() ? args.get(i) : "";
                if (arg.charAt(1) == 'd') {
                    if (value.length() != 1) {
                        throw new Invalid("the delimiter must be a single character");
                    }
                    delimiter = value.charAt(0);
                } else {
                    list = value;
                    characters = arg.charAt(1) == 'c';
                }
            } else {
                files.add(arg);
            }
        }
        if (list == null || list.isEmpty()) {
            throw new Invalid(usage);
        }
        boolean[] wanted = new boolean[MAX_POSITION + 1];
        for (String part : list.split(",", -1)) {
            int dash = part.indexOf('-');
            String first = dash < 0 ? part : part.substring(0, dash);
            String last = dash < 0 ? part : part.substring(dash + 1);
            int from = first.isEmpty() && dash == 0 ? 1 : isNumber(first) ? Integer.parseInt(first) : 0;
            int to = last.isEmpty() && dash > 0 ? MAX_POSITION + 1 : isNumber(last) ? Integer.parseInt(last) : 0;
            if (from < 1 || to < from) {
                throw new Invalid("invalid list: " + list);
            }
            Arrays.fill(wanted, Math.min(from - 1, MAX_POSITION), Math.min(to, MAX_POSITION + 1), true);
        }
        return new Cut(characters, delimiter, wanted, files);
    }

    /** Expands ranges such as "a-z". */
    private static String set(String text) throws Invalid {
        StringBuilder set = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            if (i + 2 < text.length() && text.charAt(i + 1) == '-') {
                char from = text.charAt(i);
                char to = text.charAt(i + 2);
                if (to < from || to - from > 255) {
                    throw new Invalid("invalid range");
                }
                for (int c = from; c <= to; c++) { // An int: a char would never get past U+FFFF
                    set.append((char) c);
                }
                i += 2;
            } else {
                set.append(text.charAt(i));
            }
            if (set.length() > 512) {
                throw new Invalid("set too long");
            }
        }
        return set.toString();
    }

    static void tr(List<String> args, String text, StringBuilder out) throws Invalid {
        if (args.size() != 2) {
            throw new Invalid("usage: tr SET1 SET2 | tr -d SET");
        }
        boolean delete = args.getFirst().equals("-d");
        String from = set(args.get(delete ? 1 : 0));
        String to = delete ? "" : set(args.get(1));
        if (from.isEmpty() || !delete && to.isEmpty()) {
            throw new Invalid("empty set");
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int at = from.indexOf(c);
            if (at < 0) {
                out.append(c);
            } else if (!delete) {
                out.append(to.charAt(Math.min(at, to.length() - 1)));
            }
        }
    }
}
