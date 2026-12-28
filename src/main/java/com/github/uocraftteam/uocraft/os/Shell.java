package com.github.uocraftteam.uocraft.os;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Runs one command line. It understands quotes, "~", "*", pipes and the redirections {@code >} and {@code >>}.
 */
public final class Shell {
    /** What the shell needs from the outside world: the other people logged in. */
    public interface Network {
        String hostname();

        /** One line of {@code who} for each open session. */
        List<String> who();

        /** False if {@code user} has no open session. */
        boolean write(String from, String user, String text);

        void wall(String from, String text);

        /** Tells {@code user}, if logged in, that mail arrived. */
        void mailArrived(String from, String user);
    }

    public record Result(String cwd, String output, boolean clear) {
    }

    private record Word(String text, boolean operator, boolean glob) {
    }

    private static final class Stage {
        final List<String> args = new ArrayList<>();
        @Nullable String redirect;
        boolean append;
    }

    private static final String[] HELP = {
            "Files:  ls [-laF]  cd  pwd  cat  mkdir [-p]  touch  rm [-rf]  cp [-r]  mv",
            "Text:   echo  grep [-ivnc]  wc [-lwc]  head [-n N]  tail [-n N]  tee [-a]",
            "Users:  whoami  id  who  write USER TEXT  wall TEXT",
            "Mail:   mail  mail USER TEXT  mail -d",
            "System: hostname  date  df  chmod MODE FILE  chown USER FILE  sudo CMD  clear",
            "Use | to chain commands and > or >> to save the output. Up and down repeat."
    };

    private final ServerSystem system;
    private final Network network;
    private final String user;
    private final long time;
    private String cwd;
    private final StringBuilder screen = new StringBuilder();
    private boolean clear;

    public Shell(ServerSystem system, Network network, String user, String cwd, long time) {
        this.system = system;
        this.network = network;
        this.user = user;
        this.cwd = cwd;
        this.time = time;
    }

    public static String date(long time) {
        long ticks = time + 6000; // Day starts at 06:00
        return String.format("Day %d %02d:%02d", ticks / 24000 + 1, ticks % 24000 / 1000, ticks % 1000 * 60 / 1000);
    }

    public Result run(String line) {
        system.files().setTime(time);
        if (line.length() > OsLimits.MAX_COMMAND) {
            error("sh: line too long");
        } else {
            try {
                pipeline(parse(line));
            } catch (OsException e) {
                error("sh: " + e.getMessage());
            }
        }
        return new Result(cwd, trim(screen.toString()), clear);
    }

    private static String trim(String text) {
        if (text.length() > OsLimits.MAX_OUTPUT_CHARS) {
            text = text.substring(0, OsLimits.MAX_OUTPUT_CHARS) + "\n[output truncated]\n";
        }
        String[] lines = text.split("\n", -1);
        if (lines.length > OsLimits.MAX_OUTPUT_LINES + 1) {
            return String.join("\n", List.of(lines).subList(0, OsLimits.MAX_OUTPUT_LINES)) + "\n[output truncated]\n";
        }
        return text;
    }

    private void error(String message) {
        if (screen.length() < OsLimits.MAX_OUTPUT_CHARS) {
            screen.append(message).append('\n');
        }
    }

    // ---- parsing ----

    private static List<Word> words(String line) throws OsException {
        List<Word> words = new ArrayList<>();
        StringBuilder word = null;
        boolean glob = false;
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                } else {
                    word.append(c);
                }
            } else if (c == ' ' || c == '\t' || c == '|' || c == '>') {
                if (word != null) {
                    words.add(new Word(word.toString(), false, glob));
                    word = null;
                    glob = false;
                }
                if (c == '|') {
                    words.add(new Word("|", true, false));
                } else if (c == '>') {
                    boolean twice = i + 1 < line.length() && line.charAt(i + 1) == '>';
                    words.add(new Word(twice ? ">>" : ">", true, false));
                    i += twice ? 1 : 0;
                }
            } else {
                if (word == null) {
                    word = new StringBuilder();
                }
                if (c == '"' || c == '\'') {
                    quote = c;
                } else if (c == '\\' && i + 1 < line.length()) {
                    word.append(line.charAt(++i));
                } else {
                    glob |= c == '*' || c == '?';
                    word.append(c);
                }
            }
        }
        if (quote != 0) {
            throw new OsException("syntax error: unterminated quoted string");
        }
        if (word != null) {
            words.add(new Word(word.toString(), false, glob));
        }
        return words;
    }

    private List<Stage> parse(String line) throws OsException {
        List<Word> words = words(line);
        List<Stage> stages = new ArrayList<>();
        if (words.isEmpty()) {
            return stages;
        }
        Stage stage = new Stage();
        for (int i = 0; i < words.size(); i++) {
            Word word = words.get(i);
            if (word.operator() && word.text().equals("|")) {
                if (stage.args.isEmpty() || i + 1 == words.size()) {
                    throw new OsException("syntax error near '|'");
                }
                stages.add(stage);
                stage = new Stage();
            } else if (word.operator()) {
                if (i + 1 == words.size() || words.get(i + 1).operator()) {
                    throw new OsException("syntax error near '" + word.text() + "'");
                }
                stage.redirect = tilde(words.get(++i).text());
                stage.append = word.text().equals(">>");
            } else if (word.glob()) {
                expand(tilde(word.text()), stage.args);
            } else {
                stage.args.add(tilde(word.text()));
            }
        }
        stages.add(stage);
        if (stages.size() > OsLimits.MAX_STAGES) {
            throw new OsException("pipeline too long");
        }
        return stages;
    }

    private String tilde(String word) {
        if (word.equals("~") || word.startsWith("~/")) {
            return ServerSystem.home(user) + word.substring(1);
        }
        return word;
    }

    /** Wildcards in the last part of a path. Without a match the word stays as it is. */
    private void expand(String word, List<String> args) {
        int slash = word.lastIndexOf('/');
        String directory = word.substring(0, slash + 1);
        String name = word.substring(slash + 1);
        StringBuilder regex = new StringBuilder();
        for (char c : name.toCharArray()) {
            regex.append(c == '*' ? ".*" : c == '?' ? "." : Pattern.quote(String.valueOf(c)));
        }
        // Collapsing repeated stars keeps the match cheap
        Pattern pattern = Pattern.compile(regex.toString().replaceAll("(\\.\\*)+", ".*"));
        List<String> found = new ArrayList<>();
        if (name.chars().filter(c -> c == '*').count() <= 3) {
            try {
                for (String child : system.files().list(user, path(directory.isEmpty() ? "." : directory)).keySet()) {
                    if ((!child.startsWith(".") || name.startsWith(".")) && pattern.matcher(child).matches()) {
                        found.add(directory + child);
                    }
                }
            } catch (OsException e) {
                found.clear();
            }
        }
        if (found.isEmpty()) {
            args.add(word);
        } else {
            args.addAll(found);
        }
    }

    private String path(String path) {
        return FileSystem.absolute(cwd, path);
    }

    // ---- running ----

    private void pipeline(List<Stage> stages) {
        String input = null;
        for (int i = 0; i < stages.size(); i++) {
            Stage stage = stages.get(i);
            boolean terminal = i == stages.size() - 1 && stage.redirect == null;
            StringBuilder out = new StringBuilder();
            if (!stage.args.isEmpty()) {
                List<String> args = stage.args;
                String as = user;
                if (args.getFirst().equals("sudo")) {
                    if (!system.isAdmin(user)) {
                        error(user + " is not in the sudoers file.");
                        args = List.of();
                    } else if (args.size() < 2) {
                        error("usage: sudo command");
                        args = List.of();
                    } else if (args.get(1).equals("cd") || args.get(1).equals("sudo")) {
                        error("sudo: " + args.get(1) + ": command not found");
                        args = List.of();
                    } else {
                        as = FileSystem.ROOT;
                        args = args.subList(1, args.size());
                    }
                }
                if (!args.isEmpty()) {
                    command(as, args.getFirst(), args.subList(1, args.size()), input, out, terminal);
                }
            }
            String text = out.length() > OsLimits.MAX_PIPE_CHARS ? out.substring(0, OsLimits.MAX_PIPE_CHARS) : out.toString();
            if (stage.redirect != null) {
                // Like a real shell, the redirection is done by the user, not by sudo
                try {
                    system.files().write(user, path(stage.redirect), text, stage.append);
                } catch (OsException e) {
                    error("sh: " + stage.redirect + ": " + e.getMessage());
                }
                text = "";
            }
            if (i == stages.size() - 1) {
                screen.append(text);
            }
            input = text;
        }
    }

    /** Splits "-la" style options from the other arguments. */
    private boolean options(String command, List<String> args, String known, StringBuilder flags, List<String> rest) {
        boolean done = false;
        for (String arg : args) {
            if (!done && arg.equals("--")) {
                done = true;
            } else if (!done && arg.length() > 1 && arg.startsWith("-")) {
                for (char flag : arg.substring(1).toCharArray()) {
                    if (known.indexOf(flag) < 0) {
                        error(command + ": invalid option -- '" + flag + "'");
                        return false;
                    }
                    flags.append(flag);
                }
            } else {
                rest.add(arg);
            }
        }
        return true;
    }

    private static boolean has(StringBuilder flags, char flag) {
        return flags.indexOf(String.valueOf(flag)) >= 0;
    }

    private void command(String as, String name, List<String> args, @Nullable String input, StringBuilder out, boolean terminal) {
        StringBuilder flags = new StringBuilder();
        List<String> rest = new ArrayList<>();
        FileSystem files = system.files();
        switch (name) {
            case "help" -> {
                for (String line : HELP) {
                    out.append(line).append('\n');
                }
            }
            case "clear" -> clear = true;
            case "pwd" -> out.append(cwd).append('\n');
            case "whoami" -> out.append(as).append('\n');
            case "hostname" -> out.append(network.hostname()).append('\n');
            case "date" -> out.append(date(time)).append('\n');
            case "id" -> out.append("user=").append(as).append(system.isAdmin(as) ? " groups=sudo" : "").append('\n');
            case "df" -> out.append("Filesystem  Used/Size chars   Files\n").append(network.hostname()).append(":/  ")
                    .append(files.usedChars()).append('/').append(OsLimits.MAX_TOTAL_CHARS).append("   ")
                    .append(files.count()).append('/').append(OsLimits.MAX_NODES).append('\n');
            case "echo" -> {
                boolean newline = args.isEmpty() || !args.getFirst().equals("-n");
                append(out, String.join(" ", newline ? args : args.subList(1, args.size())) + (newline ? "\n" : ""));
            }
            case "cd" -> cd(as, args);
            case "ls" -> {
                if (options(name, args, "laF1", flags, rest)) {
                    ls(as, flags, rest.isEmpty() ? List.of(".") : rest, out, terminal);
                }
            }
            case "cat" -> {
                if (args.isEmpty() && input != null) {
                    append(out, input);
                }
                for (String arg : args) {
                    try {
                        append(out, files.read(as, path(arg)));
                    } catch (OsException e) {
                        error("cat: " + arg + ": " + e.getMessage());
                    }
                }
            }
            case "mkdir" -> {
                if (options(name, args, "p", flags, rest)) {
                    mkdir(as, has(flags, 'p'), rest);
                }
            }
            case "touch" -> {
                if (args.isEmpty()) {
                    error("touch: missing file operand");
                }
                for (String arg : args) {
                    try {
                        files.touch(as, path(arg));
                    } catch (OsException e) {
                        error("touch: cannot touch '" + arg + "': " + e.getMessage());
                    }
                }
            }
            case "rm" -> {
                if (options(name, args, "rRf", flags, rest)) {
                    rm(as, has(flags, 'r') || has(flags, 'R'), has(flags, 'f'), rest);
                }
            }
            case "cp", "mv" -> {
                if (options(name, args, name.equals("cp") ? "rR" : "f", flags, rest)) {
                    transfer(as, name, has(flags, 'r') || has(flags, 'R'), rest);
                }
            }
            case "grep" -> {
                if (options(name, args, "ivnc", flags, rest)) {
                    grep(as, flags, rest, input, out);
                }
            }
            case "wc" -> {
                if (options(name, args, "lwc", flags, rest)) {
                    wc(as, flags, rest, input, out);
                }
            }
            case "head", "tail" -> head(as, name, args, input, out);
            case "tee" -> {
                if (options(name, args, "a", flags, rest)) {
                    for (String arg : rest) {
                        try {
                            files.write(as, path(arg), input == null ? "" : input, has(flags, 'a'));
                        } catch (OsException e) {
                            error("tee: " + arg + ": " + e.getMessage());
                        }
                    }
                    append(out, input == null ? "" : input);
                }
            }
            case "chmod" -> chmod(as, args);
            case "chown" -> chown(as, args);
            case "who" -> network.who().forEach(line -> out.append(line).append('\n'));
            case "write" -> write(args, input);
            case "wall" -> {
                String text = message(args, input);
                if (text.isEmpty()) {
                    error("usage: wall message");
                } else {
                    network.wall(user, text);
                }
            }
            case "mail" -> mail(args, input, out);
            default -> error(name + ": command not found");
        }
    }

    private static void append(StringBuilder out, String text) {
        if (out.length() < OsLimits.MAX_PIPE_CHARS) {
            out.append(text);
        }
    }

    private void cd(String as, List<String> args) {
        if (args.size() > 1) {
            error("cd: too many arguments");
            return;
        }
        String target = args.isEmpty() ? ServerSystem.home(user) : args.getFirst();
        try {
            Node node = system.files().get(as, path(target));
            if (!node.isDirectory()) {
                throw new OsException("Not a directory");
            }
            if (!system.files().can(as, node, 'x')) {
                throw new OsException("Permission denied");
            }
            cwd = path(target);
        } catch (OsException e) {
            error("cd: " + target + ": " + e.getMessage());
        }
    }

    private void ls(String as, StringBuilder flags, List<String> targets, StringBuilder out, boolean terminal) {
        for (String target : targets) {
            try {
                Node node = system.files().get(as, path(target));
                if (!node.isDirectory()) {
                    entry(flags, target, node, out);
                    continue;
                }
                Map<String, Node> children = system.files().list(as, path(target));
                if (targets.size() > 1) {
                    append(out, target + ":\n");
                }
                if (has(flags, 'l')) {
                    append(out, "total " + children.size() + "\n");
                }
                List<String> names = new ArrayList<>();
                for (Map.Entry<String, Node> child : children.entrySet()) {
                    if (child.getKey().startsWith(".") && !has(flags, 'a')) {
                        continue;
                    }
                    if (has(flags, 'l') || !terminal || has(flags, '1')) {
                        entry(flags, child.getKey(), child.getValue(), out);
                    } else {
                        names.add(child.getKey() + (has(flags, 'F') && child.getValue().isDirectory() ? "/" : ""));
                    }
                }
                if (!names.isEmpty()) {
                    append(out, String.join("  ", names) + "\n");
                }
            } catch (OsException e) {
                error("ls: cannot access '" + target + "': " + e.getMessage());
            }
        }
    }

    private void entry(StringBuilder flags, String name, Node node, StringBuilder out) {
        String shown = name + (has(flags, 'F') && node.isDirectory() ? "/" : "");
        if (has(flags, 'l')) {
            shown = String.format("%s %-8s %5d %s %s", node.permissions(), node.owner(), node.size(), date(node.time()), shown);
        }
        append(out, shown + "\n");
    }

    private void mkdir(String as, boolean parents, List<String> args) {
        if (args.isEmpty()) {
            error("mkdir: missing operand");
        }
        for (String arg : args) {
            try {
                String path = path(arg);
                if (!parents) {
                    system.files().mkdir(as, path);
                    continue;
                }
                String made = "/";
                for (String part : path.substring(1).split("/")) {
                    made = FileSystem.join(made, part);
                    Node node = system.files().find(as, made);
                    if (node == null) {
                        system.files().mkdir(as, made);
                    } else if (!node.isDirectory()) {
                        throw new OsException("File exists");
                    }
                }
            } catch (OsException e) {
                error("mkdir: cannot create directory '" + arg + "': " + e.getMessage());
            }
        }
    }

    private void rm(String as, boolean recursive, boolean force, List<String> args) {
        if (args.isEmpty() && !force) {
            error("rm: missing operand");
        }
        for (String arg : args) {
            try {
                system.files().remove(as, path(arg), recursive);
            } catch (OsException e) {
                if (!force || !e.getMessage().startsWith("No such")) {
                    error("rm: cannot remove '" + arg + "': " + e.getMessage());
                }
            }
        }
    }

    private void transfer(String as, String name, boolean recursive, List<String> args) {
        if (args.size() < 2) {
            error(name + ": missing destination file operand");
            return;
        }
        String destination = path(args.getLast());
        Node target = system.files().find(as, destination);
        boolean into = target != null && target.isDirectory();
        if (args.size() > 2 && !into) {
            error(name + ": target '" + args.getLast() + "' is not a directory");
            return;
        }
        for (String arg : args.subList(0, args.size() - 1)) {
            String from = path(arg);
            String to = into ? FileSystem.join(destination, FileSystem.nameOf(from)) : destination;
            try {
                if (name.equals("mv")) {
                    system.files().move(as, from, to);
                } else {
                    system.files().copy(as, from, to, recursive);
                }
            } catch (OsException e) {
                error(name + ": cannot " + (name.equals("mv") ? "move" : "copy") + " '" + arg + "': " + e.getMessage());
            }
        }
    }

    /** The text of the files, or of the pipe when there are none. */
    private String text(String as, String command, List<String> files, @Nullable String input) {
        if (files.isEmpty()) {
            if (input == null) {
                error(command + ": missing file operand");
                return "";
            }
            return input;
        }
        StringBuilder text = new StringBuilder();
        for (String file : files) {
            try {
                append(text, system.files().read(as, path(file)));
            } catch (OsException e) {
                error(command + ": " + file + ": " + e.getMessage());
            }
        }
        return text.toString();
    }

    private static List<String> lines(String text) {
        return text.lines().toList();
    }

    /** The pattern is plain text, not a regular expression, so no line can take long to search. */
    private void grep(String as, StringBuilder flags, List<String> args, @Nullable String input, StringBuilder out) {
        if (args.isEmpty()) {
            error("usage: grep [-ivnc] text [file...]");
            return;
        }
        boolean ignoreCase = has(flags, 'i');
        String wanted = ignoreCase ? args.getFirst().toLowerCase() : args.getFirst();
        List<String> lines = lines(text(as, "grep", args.subList(1, args.size()), input));
        int count = 0;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if ((ignoreCase ? line.toLowerCase() : line).contains(wanted) != has(flags, 'v')) {
                count++;
                if (!has(flags, 'c')) {
                    append(out, (has(flags, 'n') ? i + 1 + ":" : "") + line + "\n");
                }
            }
        }
        if (has(flags, 'c')) {
            out.append(count).append('\n');
        }
    }

    private void wc(String as, StringBuilder flags, List<String> args, @Nullable String input, StringBuilder out) {
        String text = text(as, "wc", args, input);
        List<String> counts = new ArrayList<>();
        if (flags.isEmpty() || has(flags, 'l')) {
            counts.add(String.valueOf(text.chars().filter(c -> c == '\n').count()));
        }
        if (flags.isEmpty() || has(flags, 'w')) {
            counts.add(String.valueOf(text.isBlank() ? 0 : text.strip().split("\\s+").length));
        }
        if (flags.isEmpty() || has(flags, 'c')) {
            counts.add(String.valueOf(text.length()));
        }
        out.append(String.join(" ", counts)).append(args.size() == 1 ? " " + args.getFirst() : "").append('\n');
    }

    private void head(String as, String name, List<String> args, @Nullable String input, StringBuilder out) {
        int count = 10;
        List<String> files = new ArrayList<>(args);
        if (!files.isEmpty() && files.getFirst().startsWith("-")) {
            String option = files.removeFirst();
            String number = option.equals("-n") && !files.isEmpty() ? files.removeFirst() : option.substring(1);
            try {
                count = Math.max(0, Integer.parseInt(number));
            } catch (NumberFormatException e) {
                error(name + ": invalid number of lines: '" + number + "'");
                return;
            }
        }
        List<String> lines = lines(text(as, name, files, input));
        int shown = Math.min(count, lines.size());
        for (String line : name.equals("head") ? lines.subList(0, shown) : lines.subList(lines.size() - shown, lines.size())) {
            append(out, line + "\n");
        }
    }

    private void chmod(String as, List<String> args) {
        if (args.size() < 2) {
            error("usage: chmod mode file...");
            return;
        }
        String mode = args.getFirst();
        boolean octal = mode.matches("[0-7]{1,4}");
        if (!octal && !mode.matches("[ugoa]*[+\\-=][rwxt]*(,[ugoa]*[+\\-=][rwxt]*)*")) {
            error("chmod: invalid mode: '" + mode + "'");
            return;
        }
        for (String arg : args.subList(1, args.size())) {
            try {
                Node node = system.files().get(as, path(arg));
                system.files().chmod(as, path(arg), octal ? Integer.parseInt(mode, 8) : symbolic(node.mode(), mode));
            } catch (OsException e) {
                error("chmod: cannot change '" + arg + "': " + e.getMessage());
            }
        }
    }

    private static int symbolic(int mode, String changes) {
        for (String change : changes.split(",")) {
            int sign = 0;
            while ("+-=".indexOf(change.charAt(sign)) < 0) {
                sign++;
            }
            String who = change.substring(0, sign);
            int mask = 0;
            if (who.isEmpty() || who.contains("a")) {
                mask = 0777;
            } else {
                mask |= who.contains("u") ? 0700 : 0;
                mask |= who.contains("g") ? 070 : 0;
                mask |= who.contains("o") ? 07 : 0;
            }
            String what = change.substring(sign + 1);
            int bits = (what.contains("r") ? 0444 : 0) | (what.contains("w") ? 0222 : 0) | (what.contains("x") ? 0111 : 0);
            bits &= mask;
            if (what.contains("t")) {
                bits |= FileSystem.STICKY;
                mask |= FileSystem.STICKY;
            }
            mode = switch (change.charAt(sign)) {
                case '+' -> mode | bits;
                case '-' -> mode & ~bits;
                default -> mode & ~mask | bits;
            };
        }
        return mode;
    }

    private void chown(String as, List<String> args) {
        if (args.size() < 2) {
            error("usage: chown user file...");
            return;
        }
        String owner = args.getFirst().split(":", 2)[0];
        if (!system.hasUser(owner) && !owner.equals(FileSystem.ROOT)) {
            error("chown: invalid user: '" + owner + "'");
            return;
        }
        for (String arg : args.subList(1, args.size())) {
            try {
                system.files().chown(as, path(arg), owner);
            } catch (OsException e) {
                error("chown: changing ownership of '" + arg + "': " + e.getMessage());
            }
        }
    }

    /** The words of a message, or what came through the pipe. */
    private static String message(List<String> words, @Nullable String input) {
        String text = words.isEmpty() && input != null ? input.strip() : String.join(" ", words);
        return text.length() > OsLimits.MAX_MESSAGE ? text.substring(0, OsLimits.MAX_MESSAGE) : text;
    }

    private void write(List<String> args, @Nullable String input) {
        String text = args.isEmpty() ? "" : message(args.subList(1, args.size()), input);
        if (text.isEmpty()) {
            error("usage: write user message");
        } else if (!network.write(user, args.getFirst(), text)) {
            error("write: " + args.getFirst() + " is not logged in");
        }
    }

    private void mail(List<String> args, @Nullable String input, StringBuilder out) {
        try {
            if (args.isEmpty() && input == null) {
                String mail = system.files().read(user, ServerSystem.mailbox(user));
                append(out, mail.isEmpty() ? "No mail for " + user + "\n" : mail);
            } else if (args.size() == 1 && args.getFirst().equals("-d")) {
                system.files().write(user, ServerSystem.mailbox(user), "", false);
            } else {
                String text = args.isEmpty() ? "" : message(args.subList(1, args.size()), input);
                if (text.isEmpty()) {
                    error("usage: mail user message");
                    return;
                }
                system.sendMail(user, args.getFirst(), text, time);
                network.mailArrived(user, args.getFirst());
            }
        } catch (OsException e) {
            error("mail: " + (args.isEmpty() ? "" : args.getFirst() + ": ") + e.getMessage());
        }
    }
}
