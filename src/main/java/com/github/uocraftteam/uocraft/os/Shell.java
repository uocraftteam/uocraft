package com.github.uocraftteam.uocraft.os;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Runs one command line. It understands quotes, "~", "*", a few variables, pipes, the redirections {@code <},
 * {@code >} and {@code >>}, and {@code ;}, {@code &&} and {@code ||} between commands.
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
        @Nullable String from;
        boolean append;
    }

    /** Name, synopsis and what it does. */
    private static final String[][] MANUAL = {
            {"ls", "ls [-laF] [path...]", "List files. -l shows permissions, owner and group."},
            {"cd", "cd [directory]", "Change directory; without one, go home."},
            {"pwd", "pwd", "Print the working directory."},
            {"cat", "cat [file...]", "Print files."},
            {"echo", "echo [-n] text", "Print the text."},
            {"mkdir", "mkdir [-p] directory...", "Make directories."},
            {"touch", "touch file...", "Create empty files."},
            {"rm", "rm [-rf] file...", "Delete. -r deletes directories."},
            {"cp", "cp [-r] source... target", "Copy files."},
            {"mv", "mv source... target", "Move or rename."},
            {"find", "find [directory] [-name pattern]", "List everything below a directory; pattern may use * and ?."},
            {"grep", "grep [-ivnc] text [file...]", "Lines that contain the text (plain text, no expressions)."},
            {"wc", "wc [-lwc] [file...]", "Count lines, words and characters."},
            {"head", "head [-n N] [file...]", "First lines."},
            {"tail", "tail [-n N] [file...]", "Last lines."},
            {"sort", "sort [-rnu] [file...]", "Sort lines. -n by number, -r backwards, -u without repeats."},
            {"uniq", "uniq [-c] [file]", "Drop repeated neighbouring lines; -c counts them."},
            {"cut", "cut -d C -f N[,M] | -c N-M [file...]", "Keep some fields or characters of each line."},
            {"tr", "tr [-d] SET1 [SET2]", "Replace or delete characters of the input; sets may use ranges like a-z."},
            {"tee", "tee [-a] file...", "Write the input to files and print it."},
            {"chmod", "chmod MODE file...", "Change permissions: 640, or u+rwx,g-w,o=r."},
            {"chown", "sudo chown user[:group] file...", "Change the owner."},
            {"chgrp", "chgrp group file...", "Change the group; yours must be one of its members."},
            {"groups", "groups [user]", "Groups of a user."},
            {"usermod", "sudo usermod -aG|-rG profesores|alumnos user", "Add a user to a group or take them out."},
            {"whoami", "whoami", "Your user name."},
            {"id", "id [user]", "A user and their groups."},
            {"who", "who", "Who is logged in."},
            {"write", "write user text", "Message someone logged in."},
            {"wall", "wall text", "Message everyone logged in."},
            {"mail", "mail [user text | -d]", "Read your mail, send it or delete it."},
            {"tasks", "tasks [id]", "The tasks of the class, or one of them."},
            {"task", "task add [-d last-day] title statement | task rm id", "Teachers: set or delete a task."},
            {"submit", "submit id file", "Students: hand a copy of a file in."},
            {"grade", "grade id user 0-10 [comment]", "Teachers: grade a submission."},
            {"hostname", "hostname", "Name of the server."},
            {"date", "date", "Day and time of the world."},
            {"df", "df", "Space used on the server."},
            {"sudo", "sudo command", "Run as root (administrator only)."},
            {"clear", "clear", "Empty the terminal."},
            {"true", "true", "Do nothing, successfully."},
            {"false", "false", "Do nothing, unsuccessfully."},
            {"man", "man command", "This help."},
            {"help", "help", "The list of commands."}
    };

    private static final String[] HELP = {
            "Files:  ls  cd  pwd  cat  mkdir  touch  rm  cp  mv  find",
            "Text:   echo  grep  wc  head  tail  sort  uniq  cut  tr  tee",
            "Users:  whoami  id  groups  who  write  wall  mail",
            "Class:  tasks  task  submit  grade",
            "Admin:  chmod  chown  chgrp  usermod  sudo",
            "System: hostname  date  df  clear  man COMMAND",
            "Join with | ; && || and redirect with < > >>. Tab completes, Up and Down repeat."
    };

    private final ServerSystem system;
    private final Network network;
    private final String user;
    private final long time;
    private String cwd;
    private final StringBuilder screen = new StringBuilder();
    private boolean clear;
    /** Whether the command that just ran reported an error, for && and ||. */
    private boolean failed;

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
                list(line);
            } catch (OsException e) {
                error("sh: " + e.getMessage());
            }
        }
        return new Result(cwd, trim(screen.toString()), clear);
    }

    /** Splits at {@code ;}, {@code &&} and {@code ||} and runs each part when its turn comes. */
    private void list(String line) throws OsException {
        List<String> commands = new ArrayList<>();
        List<String> joins = new ArrayList<>();
        char quote = 0;
        int start = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote != 0) {
                quote = c == quote ? 0 : quote;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '\\') {
                i++;
            } else if (c == ';' || c == '&' || c == '|' && i + 1 < line.length() && line.charAt(i + 1) == '|') {
                if (c == '&' && (i + 1 >= line.length() || line.charAt(i + 1) != '&')) {
                    throw new OsException("syntax error near '&'");
                }
                String join = c == ';' ? ";" : c == '&' ? "&&" : "||";
                commands.add(line.substring(start, i));
                joins.add(join);
                i += join.length() - 1;
                start = i + 1;
            }
        }
        commands.add(line.substring(Math.min(start, line.length())));
        for (int i = 0; i < commands.size(); i++) {
            // Nothing may follow a final ";", but every other join needs a command on both sides
            boolean trailing = i == commands.size() - 1 && i > 0 && joins.get(i - 1).equals(";");
            if (commands.get(i).isBlank() && commands.size() > 1 && !trailing) {
                throw new OsException("syntax error near '" + joins.get(Math.min(i, joins.size() - 1)) + "'");
            }
        }
        for (int i = 0; i < commands.size(); i++) {
            String join = i == 0 ? ";" : joins.get(i - 1);
            if (join.equals(";") || join.equals("&&") != failed) {
                pipeline(parse(commands.get(i)));
            }
        }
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
        failed = true;
        if (screen.length() < OsLimits.MAX_OUTPUT_CHARS) {
            screen.append(message).append('\n');
        }
    }

    // ---- parsing ----

    private List<Word> words(String line) throws OsException {
        List<Word> words = new ArrayList<>();
        StringBuilder word = null;
        boolean glob = false;
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote == 0 && (c == ' ' || c == '\t' || c == '|' || c == '>' || c == '<')) {
                if (word != null) {
                    words.add(new Word(word.toString(), false, glob));
                    word = null;
                    glob = false;
                }
                if (c == '|' || c == '<') {
                    words.add(new Word(String.valueOf(c), true, false));
                } else if (c == '>') {
                    boolean twice = i + 1 < line.length() && line.charAt(i + 1) == '>';
                    words.add(new Word(twice ? ">>" : ">", true, false));
                    i += twice ? 1 : 0;
                }
                continue;
            }
            if (word == null) {
                word = new StringBuilder();
            }
            if (quote != 0 && c == quote) {
                quote = 0;
            } else if (quote == 0 && (c == '"' || c == '\'')) {
                quote = c;
            } else if (quote == 0 && c == '\\' && i + 1 < line.length()) {
                word.append(line.charAt(++i));
            } else if (quote != '\'' && c == '$') {
                int end = i + 1;
                while (end < line.length() && line.charAt(end) >= 'A' && line.charAt(end) <= 'Z') {
                    end++;
                }
                String value = variable(line.substring(i + 1, end));
                if (value == null) {
                    word.append('$');
                } else {
                    word.append(value);
                    i = end - 1;
                }
            } else {
                glob |= quote == 0 && (c == '*' || c == '?');
                word.append(c);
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

    private @Nullable String variable(String name) {
        return switch (name) {
            case "USER" -> user;
            case "HOME" -> ServerSystem.home(user);
            case "PWD" -> cwd;
            case "HOSTNAME" -> network.hostname();
            default -> null;
        };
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
                if (word.text().equals("<")) {
                    stage.from = tilde(words.get(++i).text());
                } else {
                    stage.redirect = tilde(words.get(++i).text());
                    stage.append = word.text().equals(">>");
                }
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
        List<String> found = new ArrayList<>();
        try {
            for (String child : system.files().list(user, path(directory.isEmpty() ? "." : directory)).keySet()) {
                if ((!child.startsWith(".") || name.startsWith(".")) && matches(name, child)) {
                    found.add(directory + child);
                }
            }
        } catch (OsException e) {
            found.clear();
        }
        if (found.isEmpty()) {
            args.add(word);
        } else {
            args.addAll(found);
        }
    }

    /** "*" and "?" matching that never takes more than pattern times name steps. */
    static boolean matches(String pattern, String name) {
        int p = 0;
        int n = 0;
        int star = -1;
        int resume = 0;
        while (n < name.length()) {
            if (p < pattern.length() && pattern.charAt(p) == '*') {
                star = p++;
                resume = n;
            } else if (p < pattern.length() && (pattern.charAt(p) == '?' || pattern.charAt(p) == name.charAt(n))) {
                p++;
                n++;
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

    private String path(String path) {
        return FileSystem.absolute(cwd, path);
    }

    // ---- running ----

    private void pipeline(List<Stage> stages) {
        String input = null;
        for (int i = 0; i < stages.size(); i++) {
            Stage stage = stages.get(i);
            failed = false;
            if (stage.from != null) {
                try {
                    input = system.files().read(user, path(stage.from));
                } catch (OsException e) {
                    error("sh: " + stage.from + ": " + e.getMessage());
                    return;
                }
            }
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
            if (i == stages.size() - 1 && screen.length() <= OsLimits.MAX_OUTPUT_CHARS) {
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
            case "clear" -> {
                clear = true;
                screen.setLength(0);
            }
            case "true" -> {
            }
            case "false" -> failed = true;
            case "man" -> man(args, out);
            case "pwd" -> out.append(cwd).append('\n');
            case "whoami" -> out.append(as).append('\n');
            case "hostname" -> out.append(network.hostname()).append('\n');
            case "date" -> out.append(date(time)).append('\n');
            case "id", "groups" -> identity(name, args.isEmpty() ? as : args.getFirst(), out);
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
            case "chgrp" -> chgrp(as, args);
            case "usermod" -> usermod(as, args);
            case "find" -> find(as, args, out);
            case "sort" -> {
                if (options(name, args, "rnu", flags, rest)) {
                    sort(as, flags, rest, input, out);
                }
            }
            case "uniq" -> {
                if (options(name, args, "c", flags, rest)) {
                    uniq(as, has(flags, 'c'), rest, input, out);
                }
            }
            case "cut" -> cut(as, args, input, out);
            case "tr" -> tr(args, input, out);
            case "tasks" -> tasks(as, args, out);
            case "task" -> task(as, args, out);
            case "submit" -> submit(as, args, out);
            case "grade" -> grade(as, args, out);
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
            shown = String.format("%s %-8s %-10s %5d %s %s", node.permissions(), node.owner(), node.group(),
                    node.size(), date(node.time()), shown);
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
        failed |= count == 0;
    }

    private void wc(String as, StringBuilder flags, List<String> args, @Nullable String input, StringBuilder out) {
        String text = text(as, "wc", args, input);
        List<String> counts = new ArrayList<>();
        if (flags.isEmpty() || has(flags, 'l')) {
            counts.add(String.valueOf(text.chars().filter(c -> c == '\n').count()));
        }
        if (flags.isEmpty() || has(flags, 'w')) {
            int words = 0;
            for (int i = 0; i < text.length(); i++) {
                if (!Character.isWhitespace(text.charAt(i))
                        && (i == 0 || Character.isWhitespace(text.charAt(i - 1)))) {
                    words++;
                }
            }
            counts.add(String.valueOf(words));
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
        boolean octal = mode.length() <= 4 && !mode.isEmpty() && mode.chars().allMatch(c -> c >= '0' && c <= '7');
        if (!octal && !isSymbolic(mode)) {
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

    /** Whether it is a comma separated list of changes such as "u+rw". */
    private static boolean isSymbolic(String mode) {
        for (String change : mode.split(",", -1)) {
            int at = 0;
            while (at < change.length() && "ugoa".indexOf(change.charAt(at)) >= 0) {
                at++;
            }
            if (at == change.length() || "+-=".indexOf(change.charAt(at)) < 0
                    || !change.substring(at + 1).chars().allMatch(c -> "rwxt".indexOf(c) >= 0)) {
                return false;
            }
        }
        return true;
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

    private boolean knownGroup(String group) {
        return ServerSystem.GROUPS.contains(group) || system.hasUser(group) || group.equals(FileSystem.ROOT);
    }

    private void chown(String as, List<String> args) {
        if (args.size() < 2) {
            error("usage: chown user[:group] file...");
            return;
        }
        String[] owner = args.getFirst().split(":", 2);
        if (!system.hasUser(owner[0]) && !owner[0].equals(FileSystem.ROOT)) {
            error("chown: invalid user: '" + owner[0] + "'");
            return;
        }
        if (owner.length > 1 && !knownGroup(owner[1])) {
            error("chown: invalid group: '" + owner[1] + "'");
            return;
        }
        for (String arg : args.subList(1, args.size())) {
            try {
                system.files().chown(as, path(arg), owner[0]);
                if (owner.length > 1) {
                    system.files().chgrp(as, path(arg), owner[1]);
                }
            } catch (OsException e) {
                error("chown: changing ownership of '" + arg + "': " + e.getMessage());
            }
        }
    }

    private void chgrp(String as, List<String> args) {
        if (args.size() < 2) {
            error("usage: chgrp group file...");
            return;
        }
        if (!knownGroup(args.getFirst())) {
            error("chgrp: invalid group: '" + args.getFirst() + "'");
            return;
        }
        for (String arg : args.subList(1, args.size())) {
            try {
                system.files().chgrp(as, path(arg), args.getFirst());
            } catch (OsException e) {
                error("chgrp: changing group of '" + arg + "': " + e.getMessage());
            }
        }
    }

    private void usermod(String as, List<String> args) {
        if (args.size() != 3 || !args.getFirst().equals("-aG") && !args.getFirst().equals("-rG")) {
            error("usage: usermod -aG|-rG group user");
        } else if (!as.equals(FileSystem.ROOT)) {
            error("usermod: Permission denied");
        } else if (!ServerSystem.GROUPS.contains(args.get(1))) {
            error("usermod: group '" + args.get(1) + "' does not exist");
        } else if (!system.hasUser(args.get(2))) {
            error("usermod: user '" + args.get(2) + "' does not exist");
        } else {
            system.setMember(args.get(2), args.get(1), args.getFirst().equals("-aG"));
        }
    }

    private void identity(String command, String who, StringBuilder out) {
        if (!system.hasUser(who) && !who.equals(FileSystem.ROOT)) {
            error(command + ": '" + who + "': no such user");
            return;
        }
        String groups = String.join(" ", system.groupsOf(who)) + (system.isAdmin(who) ? " sudo" : "");
        out.append(command.equals("id") ? "user=" + who + " groups=" + groups.replace(' ', ',') : groups).append('\n');
    }

    private void man(List<String> args, StringBuilder out) {
        if (args.isEmpty()) {
            error("What manual page do you want?");
            return;
        }
        for (String[] page : MANUAL) {
            if (page[0].equals(args.getFirst())) {
                out.append(page[1]).append("\n    ").append(page[2]).append('\n');
                return;
            }
        }
        error("No manual entry for " + args.getFirst());
    }

    private void find(String as, List<String> args, StringBuilder out) {
        List<String> rest = new ArrayList<>(args);
        String pattern = "*";
        int at = rest.indexOf("-name");
        if (at >= 0) {
            if (at != rest.size() - 2) {
                error("usage: find [directory] [-name pattern]");
                return;
            }
            pattern = rest.getLast();
            rest = rest.subList(0, at);
        }
        for (String start : rest.isEmpty() ? List.of(".") : rest) {
            try {
                Node node = system.files().get(as, path(start));
                String name = FileSystem.nameOf(path(start));
                if (matches(pattern, name)) {
                    append(out, start + "\n");
                }
                if (node.isDirectory()) {
                    walk(as, path(start), start, pattern, out);
                }
            } catch (OsException e) {
                error("find: '" + start + "': " + e.getMessage());
            }
        }
    }

    /** Bounded by the number of files of the server and by the depth limit. */
    private void walk(String as, String directory, String shown, String pattern, StringBuilder out) {
        try {
            for (Map.Entry<String, Node> child : system.files().list(as, directory).entrySet()) {
                String name = shown.endsWith("/") ? shown + child.getKey() : shown + "/" + child.getKey();
                if (matches(pattern, child.getKey())) {
                    append(out, name + "\n");
                }
                if (child.getValue().isDirectory()) {
                    walk(as, FileSystem.join(directory, child.getKey()), name, pattern, out);
                }
            }
        } catch (OsException e) {
            error("find: '" + shown + "': " + e.getMessage());
        }
    }

    private static double number(String line) {
        String text = line.strip();
        int end = text.startsWith("-") ? 1 : 0;
        boolean dot = false;
        while (end < text.length() && end < 15
                && (text.charAt(end) >= '0' && text.charAt(end) <= '9' || text.charAt(end) == '.' && !dot)) {
            dot |= text.charAt(end++) == '.';
        }
        String digits = text.substring(0, end);
        return digits.chars().anyMatch(c -> c >= '0' && c <= '9') ? Double.parseDouble(digits) : 0;
    }

    private void sort(String as, StringBuilder flags, List<String> files, @Nullable String input, StringBuilder out) {
        Comparator<String> order = has(flags, 'n')
                ? Comparator.<String>comparingDouble(Shell::number).thenComparing(Comparator.naturalOrder())
                : Comparator.naturalOrder();
        Stream<String> lines = text(as, "sort", files, input).lines()
                .sorted(has(flags, 'r') ? order.reversed() : order);
        (has(flags, 'u') ? lines.distinct() : lines).forEach(line -> append(out, line + "\n"));
    }

    private void uniq(String as, boolean count, List<String> files, @Nullable String input, StringBuilder out) {
        List<String> lines = lines(text(as, "uniq", files, input));
        int same = 0;
        for (int i = 0; i < lines.size(); i++) {
            same++;
            if (i + 1 == lines.size() || !lines.get(i).equals(lines.get(i + 1))) {
                append(out, (count ? same + " " : "") + lines.get(i) + "\n");
                same = 0;
            }
        }
    }

    /** A small positive number, or 0 if the text is not one. */
    private static int small(String text) {
        return !text.isEmpty() && text.length() <= 5 && text.chars().allMatch(c -> c >= '0' && c <= '9')
                ? Integer.parseInt(text) : 0;
    }

    private void cut(String as, List<String> args, @Nullable String input, StringBuilder out) {
        char delimiter = '\t';
        String fields = null;
        String characters = null;
        List<String> files = new ArrayList<>();
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            if (arg.startsWith("-d") || arg.startsWith("-f") || arg.startsWith("-c")) {
                String value = arg.length() > 2 ? arg.substring(2) : i + 1 < args.size() ? args.get(++i) : "";
                if (arg.charAt(1) == 'd' && value.length() == 1) {
                    delimiter = value.charAt(0);
                } else if (arg.charAt(1) == 'f') {
                    fields = value;
                } else if (arg.charAt(1) == 'c') {
                    characters = value;
                } else {
                    error("cut: the delimiter must be a single character");
                    return;
                }
            } else {
                files.add(arg);
            }
        }
        String list = fields != null ? fields : characters;
        List<int[]> ranges = new ArrayList<>();
        for (String range : list == null ? new String[0] : list.split(",")) {
            int dash = range.indexOf('-');
            int from = dash == 0 ? 1 : small(dash < 0 ? range : range.substring(0, dash));
            int to = dash < 0 ? from : dash == range.length() - 1 ? Integer.MAX_VALUE : small(range.substring(dash + 1));
            if (from < 1 || to < from) {
                ranges.clear();
                break;
            }
            ranges.add(new int[]{from, to});
        }
        if (ranges.isEmpty()) {
            error("usage: cut -d C -f N | -c N-M [file...]");
            return;
        }
        for (String line : lines(text(as, "cut", files, input))) {
            List<String> parts = new ArrayList<>();
            if (fields == null) {
                line.chars().forEach(c -> parts.add(String.valueOf((char) c)));
            } else {
                int start = 0;
                for (int end = line.indexOf(delimiter); end >= 0; end = line.indexOf(delimiter, start)) {
                    parts.add(line.substring(start, end));
                    start = end + 1;
                }
                parts.add(line.substring(start));
            }
            List<String> kept = new ArrayList<>();
            for (int i = 0; i < parts.size(); i++) {
                int position = i + 1;
                if (ranges.stream().anyMatch(range -> position >= range[0] && position <= range[1])) {
                    kept.add(parts.get(i));
                }
            }
            append(out, String.join(fields == null ? "" : String.valueOf(delimiter), kept) + "\n");
        }
    }

    /** Longest set of characters of {@code tr}, and widest range in it. */
    private static final int MAX_SET = 256;

    /** Expands ranges such as a-z and the escape of a new line. */
    private static String set(String text) {
        StringBuilder set = new StringBuilder();
        for (int i = 0; i < text.length() && set.length() < MAX_SET; i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length() && text.charAt(i + 1) == 'n') {
                set.append('\n');
                i++;
            } else if (i + 2 < text.length() && text.charAt(i + 1) == '-' && text.charAt(i + 2) >= c
                    && text.charAt(i + 2) - c < MAX_SET) {
                // Counted with an int: a char would wrap around after the last one and never end
                for (int in = c, last = text.charAt(i + 2); in <= last && set.length() < MAX_SET; in++) {
                    set.append((char) in);
                }
                i += 2;
            } else {
                set.append(c);
            }
        }
        return set.toString();
    }

    private void tr(List<String> args, @Nullable String input, StringBuilder out) {
        boolean delete = !args.isEmpty() && args.getFirst().equals("-d");
        if (args.size() != 2 || input == null) {
            error("usage: command | tr [-d] SET1 [SET2]");
            return;
        }
        String from = set(args.get(delete ? 1 : 0));
        String to = delete ? "" : set(args.get(1));
        if (!delete && to.isEmpty()) {
            error("tr: SET2 must not be empty");
            return;
        }
        StringBuilder result = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            int at = from.indexOf(c);
            if (at < 0) {
                result.append(c);
            } else if (!delete) {
                result.append(to.charAt(Math.min(at, to.length() - 1)));
            }
        }
        append(out, result.toString());
    }

    // ---- the class ----

    private void tasks(String as, List<String> args, StringBuilder out) {
        boolean teacher = Classroom.teaches(system, as);
        if (args.isEmpty()) {
            List<Classroom.Task> tasks = Classroom.tasks(system);
            if (tasks.isEmpty()) {
                append(out, "No tasks.\n");
            }
            for (Classroom.Task task : tasks) {
                String state;
                if (teacher) {
                    List<Classroom.Work> works = Classroom.works(system, task.id());
                    state = works.stream().filter(Classroom.Work::submitted).count() + "/" + works.size() + " in";
                } else {
                    Classroom.Work work = Classroom.work(system, task.id(), as);
                    state = !work.grade().isEmpty() ? "grade " + work.grade() : work.submitted() ? "handed in"
                            : task.closed(time) ? "missed" : "pending";
                }
                append(out, task.id() + "  " + task.title() + (task.deadline() == 0 ? "" : "  (day " + task.deadline() + ")")
                        + "  [" + state + "]\n");
            }
            return;
        }
        try {
            Classroom.Task task = Classroom.task(system, small(args.getFirst()));
            append(out, "Task " + task.id() + ": " + task.title() + "\nBy " + task.author() + ", "
                    + (task.deadline() == 0 ? "no deadline" : "until day " + task.deadline()) + "\n" + task.statement() + "\n");
            List<Classroom.Work> works = teacher ? Classroom.works(system, task.id())
                    : List.of(Classroom.work(system, task.id(), as));
            for (Classroom.Work work : works) {
                append(out, "  " + work.student() + ": " + (!work.submitted() ? "nothing handed in"
                        : work.grade().isEmpty() ? "handed in" : "grade " + work.grade()
                        + (work.comment().isEmpty() ? "" : " - " + work.comment())) + "\n");
            }
            if (teacher) {
                append(out, "Read a submission with: cat " + Classroom.submission(task.id(), "USER") + "\n");
            }
        } catch (OsException e) {
            error("tasks: " + e.getMessage());
        }
    }

    private void task(String as, List<String> args, StringBuilder out) {
        List<String> rest = new ArrayList<>(args);
        String action = rest.isEmpty() ? "" : rest.removeFirst();
        try {
            if (action.equals("rm") && rest.size() == 1) {
                Classroom.remove(system, as, small(rest.getFirst()));
                return;
            }
            long deadline = 0;
            if (action.equals("add") && rest.size() > 2 && rest.getFirst().equals("-d")) {
                deadline = small(rest.get(1));
                if (deadline == 0) {
                    error("task: invalid day: '" + rest.get(1) + "'");
                    return;
                }
                rest = rest.subList(2, rest.size());
            }
            if (!action.equals("add") || rest.size() < 2) {
                error("usage: task add [-d last-day] title statement | task rm id");
                return;
            }
            int id = Classroom.create(system, as, rest.getFirst(), deadline,
                    String.join(" ", rest.subList(1, rest.size())), time);
            append(out, "Task " + id + " created.\n");
        } catch (OsException e) {
            error("task: " + e.getMessage());
        }
    }

    private void submit(String as, List<String> args, StringBuilder out) {
        if (args.size() != 2) {
            error("usage: submit task file");
            return;
        }
        try {
            // Read as the user: nobody can hand in what they cannot read
            String text = system.files().read(as, path(args.get(1)));
            Classroom.submit(system, user, small(args.getFirst()), text, time);
            append(out, "Handed in " + args.get(1) + " for task " + args.getFirst() + ".\n");
        } catch (OsException e) {
            error("submit: " + e.getMessage());
        }
    }

    private void grade(String as, List<String> args, StringBuilder out) {
        if (args.size() < 3) {
            error("usage: grade task user 0-10 [comment]");
            return;
        }
        try {
            boolean mailed = Classroom.grade(system, as, small(args.getFirst()), args.get(1), args.get(2),
                    String.join(" ", args.subList(3, args.size())), time);
            if (mailed) {
                network.mailArrived(user, args.get(1));
            }
            append(out, "Graded " + args.get(1) + (mailed ? ".\n" : ", but their mailbox is full.\n"));
        } catch (OsException e) {
            error("grade: " + e.getMessage());
        }
    }

    // ---- completion ----

    /** What Tab does: how the line continues up to the cursor, and the choices when there are several. */
    public record Completion(String addition, List<String> choices) {
    }

    public Completion complete(String line) {
        int start = line.length();
        while (start > 0 && " |;&<>".indexOf(line.charAt(start - 1)) < 0) {
            start--;
        }
        String word = line.substring(start);
        String before = line.substring(0, start).stripTrailing();
        if (before.endsWith("sudo")) {
            before = before.substring(0, before.length() - 4).stripTrailing();
        }
        boolean command = (before.isEmpty() || "|;&".indexOf(before.charAt(before.length() - 1)) >= 0)
                && word.indexOf('/') < 0;
        List<String> found = new ArrayList<>();
        String prefix = word;
        if (command) {
            for (String[] page : MANUAL) {
                if (page[0].startsWith(word)) {
                    found.add(page[0] + " ");
                }
            }
        } else {
            int slash = word.lastIndexOf('/');
            String directory = word.substring(0, slash + 1);
            prefix = word.substring(slash + 1);
            try {
                for (Map.Entry<String, Node> child : system.files()
                        .list(user, path(directory.isEmpty() ? "." : tilde(directory))).entrySet()) {
                    if (child.getKey().startsWith(prefix) && (!child.getKey().startsWith(".") || prefix.startsWith("."))) {
                        // Names with spaces need their spaces escaped to stay one word
                        found.add(child.getKey().replace(" ", "\\ ") + (child.getValue().isDirectory() ? "/" : " "));
                    }
                }
            } catch (OsException e) {
                return new Completion("", List.of());
            }
        }
        if (found.isEmpty()) {
            return new Completion("", List.of());
        }
        found.sort(Comparator.naturalOrder());
        String common = found.getFirst();
        for (String choice : found) {
            int same = 0;
            while (same < Math.min(common.length(), choice.length()) && common.charAt(same) == choice.charAt(same)) {
                same++;
            }
            common = common.substring(0, same);
        }
        String addition = common.length() > prefix.length() ? common.substring(prefix.length()) : "";
        return new Completion(addition,
                found.size() > 1 ? found.stream().map(String::strip).limit(OsLimits.MAX_OUTPUT_LINES).toList() : List.of());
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
