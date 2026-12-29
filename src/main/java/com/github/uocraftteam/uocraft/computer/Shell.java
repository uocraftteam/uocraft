package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Runs what is typed in a terminal, on the server. Everything is simulated. Messages are in English, as in Unix.
 */
public final class Shell {
    public static final int MAX_LINE = 256;
    /** Lines that one command can print. */
    public static final int MAX_OUTPUT_LINES = 200;
    /** Characters that can go through a pipe. */
    public static final int MAX_PIPE_CHARS = 16384;

    public record Result(List<String> lines, boolean clear) {
    }

    /** A computer that commands are reaching, and what may be done on it. */
    private record Target(ComputerBlockEntity computer, boolean admin) {
        VirtualFileSystem disk() {
            return computer.disk();
        }

        boolean canWrite(String path) {
            return admin || Shell.userCanWrite(path);
        }
    }

    private static final class Failure extends Exception {
        Failure(String message) {
            super(message, null, false, false);
        }
    }

    private final ServerPlayer player;
    private final Session session;
    private final Lan lan;
    private final List<String> terminal = new ArrayList<>();
    private boolean clear;
    /** Whether the command being run has failed, for "&&" and "||". */
    private boolean failed;

    private Shell(ServerPlayer player, Session session, Lan lan) {
        this.player = player;
        this.session = session;
        this.lan = lan;
    }

    public static Result run(ServerPlayer player, Session session, ComputerBlockEntity local, String line) {
        Shell shell = new Shell(player, session, Lan.from((ServerLevel) player.level(), local));
        shell.run(line);
        List<String> lines = shell.terminal;
        if (lines.size() > MAX_OUTPUT_LINES) {
            lines = new ArrayList<>(lines.subList(0, MAX_OUTPUT_LINES));
            lines.add("[output truncated]");
        }
        return new Result(lines, shell.clear);
    }

    /** Where files can be written by who is not the owner of the computer. */
    static boolean userCanWrite(String path) {
        return !path.equals(VirtualFileSystem.HOME) && !path.equals("/tmp")
                && (VirtualFileSystem.isWithin(path, VirtualFileSystem.HOME) || VirtualFileSystem.isWithin(path, "/tmp"));
    }

    /** The owner is root. A computer nobody placed (by command) is managed by whoever sits at it. */
    static boolean isAdmin(ServerPlayer player, ComputerBlockEntity computer, boolean local) {
        return computer.owner() == null ? local : computer.owner().equals(player.getUUID());
    }

    public static String prompt(ServerPlayer player, Session session, ComputerBlockEntity local) {
        String cwd = session.current().cwd;
        if (VirtualFileSystem.isWithin(cwd, VirtualFileSystem.HOME)) {
            cwd = "~" + cwd.substring(VirtualFileSystem.HOME.length());
        }
        String host = session.stack.size() == 1 ? local.hostname() : session.current().name;
        return player.getGameProfile().name() + "@" + host + ":" + cwd + "$ ";
    }

    private void run(String line) {
        if (line.length() > MAX_LINE) {
            fail("sh: line too long");
            return;
        }
        List<CommandLine.Command> commands;
        try {
            commands = CommandLine.parse(VirtualFileSystem.clean(line).replace('\n', ' '));
        } catch (CommandLine.SyntaxError e) {
            fail("sh: " + e.getMessage());
            return;
        }
        for (CommandLine.Command command : commands) {
            if (command.joiner().equals("&&") && failed || command.joiner().equals("||") && !failed) {
                continue;
            }
            boolean leaving = command.stages().getFirst().words().getFirst().equals("exit");
            if (!leaving && !checkHops()) {
                return;
            }
            pipeline(command.stages());
        }
        if (session.stack.size() > 1) {
            lan.byDisk(session.current().disk).ifPresent(host -> lan.traffic(lan.local(), host));
        }
    }

    private void pipeline(List<CommandLine.Stage> stages) {
        String input = null;
        for (int i = 0; i < stages.size(); i++) {
            CommandLine.Stage stage = stages.get(i);
            StringBuilder out = new StringBuilder();
            failed = false;
            execute(stage.words(), input, out);
            if (out.length() > MAX_PIPE_CHARS) {
                out.setLength(MAX_PIPE_CHARS);
            }
            if (stage.redirect() != null) {
                redirect(stage, out.toString());
                input = "";
            } else {
                input = out.toString();
                if (i == stages.size() - 1 && terminal.size() <= MAX_OUTPUT_LINES) {
                    input.lines().forEach(terminal::add);
                }
            }
        }
    }

    private void fail(String message) {
        failed = true;
        if (terminal.size() <= MAX_OUTPUT_LINES) {
            terminal.add(message);
        }
    }

    /** Drops the remote sessions that can no longer be reached. */
    private boolean checkHops() {
        for (int i = 1; i < session.stack.size(); i++) {
            var hop = session.stack.get(i);
            boolean reachable = lan.online() && lan.byDisk(hop.disk)
                    .filter(host -> host.computer().allowsSsh(player)).isPresent();
            if (!reachable) {
                fail("Connection to " + hop.name + " closed by remote host.");
                while (session.stack.size() > i) {
                    session.stack.removeLast();
                }
                return false;
            }
        }
        return true;
    }

    /** The computer where the commands run. */
    private Target current() {
        if (session.stack.size() == 1 || lan.byDisk(session.current().disk).isEmpty()) {
            if (session.stack.size() > 1) {
                session.stack.subList(1, session.stack.size()).clear();
            }
            return target(lan.local(), true);
        }
        return target(lan.byDisk(session.current().disk).orElseThrow().computer(), false);
    }

    private Target target(ComputerBlockEntity computer, boolean local) {
        return new Target(computer, isAdmin(player, computer, local));
    }

    private String path(String typed) {
        return VirtualFileSystem.normalize(session.current().cwd, typed);
    }

    private void redirect(CommandLine.Stage stage, String text) {
        try {
            write(current(), path(stage.redirect()), text, stage.append());
        } catch (FsException e) {
            fail("sh: " + stage.redirect() + ": " + e.getMessage());
        }
    }

    private static void write(Target target, String path, String content, boolean append) throws FsException {
        requireWrite(target, path);
        target.disk().write(path, content, append);
        target.computer().diskChanged();
    }

    private static void requireWrite(Target target, String path) throws FsException {
        if (!target.canWrite(path)) {
            throw new FsException("Permission denied");
        }
    }

    private void execute(List<String> words, @Nullable String input, StringBuilder out) {
        String command = words.getFirst();
        List<String> args = words.subList(1, words.size());
        try {
            switch (command) {
                case "help" -> help(out);
                case "pwd" -> line(out, session.current().cwd);
                case "cd" -> cd(args);
                case "ls" -> ls(args, out);
                case "cat" -> cat(args, input, out);
                case "echo" -> echo(args, out);
                case "mkdir" -> mkdir(args);
                case "touch" -> touch(args);
                case "rm" -> rm(args);
                case "cp" -> copyOrMove("cp", args);
                case "mv" -> copyOrMove("mv", args);
                case "grep" -> grep(args, input, out);
                case "wc" -> wc(args, input, out);
                case "head" -> head(args, input, out);
                case "clear" -> {
                    terminal.clear();
                    clear = true;
                }
                case "whoami" -> line(out, player.getGameProfile().name());
                case "hostname" -> hostname(args, out);
                case "ip" -> ip(out);
                case "ping" -> ping(args, out);
                case "arp" -> arp(out);
                case "nmap" -> nmap(args, out);
                case "ssh" -> ssh(args);
                case "exit" -> exit();
                case "scp" -> scp(args);
                case "curl" -> curl(args, out);
                case "sshd" -> sshd(args, out);
                case "man" -> man(args, out);
                case "sort" -> TextCommands.sort(args, source(TextCommands.files(args), input), out);
                case "uniq" -> TextCommands.uniq(args, source(TextCommands.files(args), input), out);
                case "cut" -> cut(args, input, out);
                case "tr" -> tr(args, input, out);
                case "find" -> find(args, out);
                case "msg" -> msg(args);
                case "mesg" -> mesg(args, out);
                case "traceroute" -> traceroute(args, out);
                default -> fail(command + ": command not found");
            }
        } catch (Failure | TextCommands.Invalid e) {
            fail(command + ": " + e.getMessage());
        }
    }

    private static void line(StringBuilder out, String text) {
        out.append(text).append('\n');
    }

    private static void help(StringBuilder out) {
        line(out, "Files:   ls  cd  pwd  cat  mkdir  touch  rm  cp  mv  find");
        line(out, "Text:    echo  grep  wc  head  sort  uniq  cut  tr   and  |  >  >>");
        line(out, "System:  help  man  clear  whoami  hostname   and  ;  &&  ||");
        line(out, "Network: ip  ping  arp  nmap  traceroute  curl  scp  msg  mesg");
        line(out, "Remote:  ssh  exit  sshd");
        line(out, "Type 'man command' for details. Tab completes names.");
    }

    private void man(List<String> args, StringBuilder out) throws Failure {
        if (args.size() != 1) {
            throw new Failure("What manual page do you want?");
        }
        List<String> page = Manual.page(args.getFirst());
        if (page == null) {
            throw new Failure("No manual entry for " + args.getFirst());
        }
        page.forEach(text -> line(out, text));
    }

    private void cut(List<String> args, @Nullable String input, StringBuilder out) throws Failure, TextCommands.Invalid {
        TextCommands.Cut cut = TextCommands.parseCut(args);
        cut.apply(source(cut.files(), input), out);
    }

    private void tr(List<String> args, @Nullable String input, StringBuilder out) throws Failure, TextCommands.Invalid {
        if (input == null) {
            throw new Failure("reads from a pipe: cat file | tr a-z A-Z");
        }
        TextCommands.tr(args, input, out);
    }

    private void find(List<String> args, StringBuilder out) throws Failure {
        String start = ".";
        String name = null;
        String type = "";
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            boolean valueFollows = i + 1 < args.size();
            if (arg.equals("-name") && valueFollows) {
                name = args.get(++i);
            } else if (arg.equals("-type") && valueFollows) {
                type = args.get(++i);
            } else if (!arg.startsWith("-") && i == 0) {
                start = arg;
            } else {
                throw new Failure("usage: find [dir] [-name pattern] [-type f|d]");
            }
        }
        if (!type.isEmpty() && !type.equals("f") && !type.equals("d")) {
            throw new Failure("usage: find [dir] [-name pattern] [-type f|d]");
        }
        VirtualFileSystem disk = current().disk();
        String path = path(start);
        if (!disk.exists(path)) {
            throw new Failure(start + ": No such file or directory");
        }
        walk(disk, path, start, name, type, out);
    }

    /** Bounded by the number of files and the depth that a disk allows. */
    private static void walk(VirtualFileSystem disk, String path, String shown, @Nullable String name, String type,
                             StringBuilder out) {
        boolean directory = disk.isDirectory(path);
        if ((type.isEmpty() || type.equals("d") == directory)
                && (name == null || TextCommands.matches(name, VirtualFileSystem.name(path)))) {
            line(out, shown);
        }
        if (directory) {
            try {
                for (String child : disk.list(path)) {
                    walk(disk, VirtualFileSystem.normalize(path, child), shown.endsWith("/") ? shown + child : shown + "/" + child,
                            name, type, out);
                }
            } catch (FsException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private void msg(List<String> args) throws Failure {
        if (args.size() < 2) {
            throw new Failure("usage: msg host|all text");
        }
        String error = Chat.send(player, lan, current().computer(), args.getFirst(), String.join(" ", args.subList(1, args.size())));
        if (error != null) {
            throw new Failure(error);
        }
    }

    private void mesg(List<String> args, StringBuilder out) throws Failure {
        Target target = current();
        if (args.isEmpty()) {
            line(out, "is " + (Chat.accepts(target.computer()) ? "y" : "n"));
            return;
        }
        if (args.size() != 1 || !args.getFirst().equals("y") && !args.getFirst().equals("n")) {
            throw new Failure("usage: mesg [y|n]");
        }
        try {
            write(target, Chat.SETTING_FILE, args.getFirst() + "\n", false);
        } catch (FsException e) {
            throw new Failure(e.getMessage());
        }
    }

    private void traceroute(List<String> args, StringBuilder out) throws Failure {
        if (args.size() != 1) {
            throw new Failure("usage: traceroute host");
        }
        Lan.Host host = reach(args.getFirst());
        String ip = isSelfName(args.getFirst()) ? "127.0.0.1" : host.ip();
        List<BlockPos> path = traffic(host);
        int cables = lan.cables(path);
        line(out, "traceroute to " + args.getFirst() + " (" + ip + ")");
        line(out, " 1  " + host.name() + " (" + ip + ")  " + cables + " cable segment" + (cables == 1 ? "" : "s"));
    }

    /** Lights up the way from the computer where the command runs to another machine, and returns it. */
    private List<BlockPos> traffic(Lan.Host to) {
        return lan.traffic(current().computer(), to);
    }

    /** Splits the options from the rest, failing on the ones the command does not have. */
    private static List<String> options(List<String> args, String allowed, StringBuilder flags) throws Failure {
        List<String> rest = new ArrayList<>();
        for (String arg : args) {
            if (arg.length() > 1 && arg.startsWith("-")) {
                for (char flag : arg.substring(1).toCharArray()) {
                    if (allowed.indexOf(flag) < 0) {
                        throw new Failure("invalid option -- '" + flag + "'");
                    }
                    flags.append(flag);
                }
            } else {
                rest.add(arg);
            }
        }
        return rest;
    }

    private void cd(List<String> args) throws Failure {
        if (args.size() > 1) {
            throw new Failure("too many arguments");
        }
        String typed = args.isEmpty() ? VirtualFileSystem.HOME : args.getFirst();
        String path = path(typed);
        if (!current().disk().exists(path)) {
            throw new Failure(typed + ": No such file or directory");
        }
        if (!current().disk().isDirectory(path)) {
            throw new Failure(typed + ": Not a directory");
        }
        session.current().cwd = path;
    }

    private void ls(List<String> args, StringBuilder out) throws Failure {
        StringBuilder flags = new StringBuilder();
        List<String> paths = options(args, "la1", flags);
        boolean details = flags.indexOf("l") >= 0;
        boolean all = flags.indexOf("a") >= 0;
        if (paths.isEmpty()) {
            paths = List.of(".");
        }
        VirtualFileSystem disk = current().disk();
        for (String typed : paths) {
            String path = path(typed);
            if (!disk.exists(path)) {
                fail("ls: cannot access '" + typed + "': No such file or directory");
                continue;
            }
            if (!disk.isDirectory(path)) {
                line(out, details ? describe(disk, path, typed) : typed);
                continue;
            }
            if (paths.size() > 1) {
                line(out, typed + ":");
            }
            try {
                List<String> names = disk.list(path).stream()
                        .filter(name -> all || !name.startsWith("."))
                        .toList();
                for (String name : names) {
                    String child = VirtualFileSystem.normalize(path, name);
                    String shown = disk.isDirectory(child) ? name + "/" : name;
                    line(out, details ? describe(disk, child, shown) : shown);
                }
            } catch (FsException e) {
                throw new Failure(typed + ": " + e.getMessage());
            }
        }
    }

    private static String describe(VirtualFileSystem disk, String path, String shown) {
        boolean directory = disk.isDirectory(path);
        boolean shared = userCanWrite(path) || path.equals(VirtualFileSystem.HOME) || path.equals("/tmp");
        String mode = directory ? shared ? "drwxrwxrwx" : "drwxr-xr-x" : shared ? "-rw-rw-rw-" : "-rw-r--r--";
        int size;
        try {
            size = directory ? 0 : disk.read(path).length();
        } catch (FsException e) {
            size = 0;
        }
        return String.format(Locale.ROOT, "%s %-4s %5d  %s", mode, shared ? "user" : "root", size, shown);
    }

    private String readFile(String typed) throws Failure {
        try {
            return current().disk().read(path(typed));
        } catch (FsException e) {
            throw new Failure(typed + ": " + e.getMessage());
        }
    }

    private void cat(List<String> args, @Nullable String input, StringBuilder out) {
        if (args.isEmpty()) {
            out.append(input == null ? "" : input);
            return;
        }
        for (String typed : args) {
            try {
                if (out.length() <= MAX_PIPE_CHARS) {
                    out.append(readFile(typed));
                }
            } catch (Failure e) {
                fail("cat: " + e.getMessage());
            }
        }
    }

    private static void echo(List<String> args, StringBuilder out) {
        boolean newline = args.isEmpty() || !args.getFirst().equals("-n");
        out.append(String.join(" ", newline ? args : args.subList(1, args.size())));
        if (newline) {
            out.append('\n');
        }
    }

    private void mkdir(List<String> args) throws Failure {
        StringBuilder flags = new StringBuilder();
        List<String> paths = options(args, "p", flags);
        if (paths.isEmpty()) {
            throw new Failure("missing operand");
        }
        Target target = current();
        for (String typed : paths) {
            try {
                String path = path(typed);
                if (!(flags.length() > 0 && target.disk().isDirectory(path))) {
                    requireWrite(target, path);
                    target.disk().mkdir(path, flags.length() > 0);
                    target.computer().diskChanged();
                }
            } catch (FsException e) {
                fail("mkdir: cannot create directory '" + typed + "': " + e.getMessage());
            }
        }
    }

    private void touch(List<String> args) throws Failure {
        if (args.isEmpty()) {
            throw new Failure("missing file operand");
        }
        Target target = current();
        for (String typed : args) {
            String path = path(typed);
            try {
                if (!target.disk().exists(path)) {
                    write(target, path, "", false);
                }
            } catch (FsException e) {
                fail("touch: cannot touch '" + typed + "': " + e.getMessage());
            }
        }
    }

    private void rm(List<String> args) throws Failure {
        StringBuilder flags = new StringBuilder();
        List<String> paths = options(args, "rfR", flags);
        boolean force = flags.indexOf("f") >= 0;
        boolean recursive = flags.indexOf("r") >= 0 || flags.indexOf("R") >= 0;
        if (paths.isEmpty() && !force) {
            throw new Failure("missing operand");
        }
        Target target = current();
        for (String typed : paths) {
            String path = path(typed);
            if (!target.disk().exists(path) && force) {
                continue;
            }
            try {
                if (target.disk().exists(path)) {
                    requireWrite(target, path);
                }
                target.disk().remove(path, recursive);
                target.computer().diskChanged();
            } catch (FsException e) {
                fail("rm: cannot remove '" + typed + "': " + e.getMessage());
            }
        }
    }

    private void copyOrMove(String command, List<String> args) throws Failure {
        boolean move = command.equals("mv");
        StringBuilder flags = new StringBuilder();
        List<String> paths = options(args, move ? "f" : "rR", flags);
        if (paths.size() != 2) {
            throw new Failure(paths.size() < 2 ? "missing file operand" : "too many arguments");
        }
        Target target = current();
        VirtualFileSystem disk = target.disk();
        String from = path(paths.get(0));
        String to = path(paths.get(1));
        if (disk.isDirectory(to)) {
            to = VirtualFileSystem.normalize(to, VirtualFileSystem.name(from));
        }
        if (!move && disk.isDirectory(from) && flags.isEmpty()) {
            throw new Failure("-r not specified; omitting directory '" + paths.get(0) + "'");
        }
        try {
            requireWrite(target, to);
            if (move) {
                requireWrite(target, from);
                disk.move(from, to);
            } else {
                disk.copy(from, to);
            }
            target.computer().diskChanged();
        } catch (FsException e) {
            throw new Failure("cannot " + (move ? "move" : "copy") + " '" + paths.get(0) + "' to '" + paths.get(1) + "': " + e.getMessage());
        }
    }

    /** The files named, or what comes from the pipe if there are none. */
    private String source(List<String> files, @Nullable String input) throws Failure {
        if (files.isEmpty()) {
            if (input == null) {
                throw new Failure("missing file operand");
            }
            return input;
        }
        StringBuilder text = new StringBuilder();
        for (String file : files) {
            if (text.length() <= MAX_PIPE_CHARS) {
                text.append(readFile(file));
            }
        }
        return text.toString();
    }

    private void grep(List<String> args, @Nullable String input, StringBuilder out) throws Failure {
        StringBuilder flags = new StringBuilder();
        List<String> rest = options(args, "ivn", flags);
        if (rest.isEmpty()) {
            throw new Failure("usage: grep [-i] [-v] [-n] pattern [file...]");
        }
        boolean ignoreCase = flags.indexOf("i") >= 0;
        String pattern = ignoreCase ? rest.getFirst().toLowerCase(Locale.ROOT) : rest.getFirst();
        List<String> lines = source(rest.subList(1, rest.size()), input).lines().toList();
        int before = out.length();
        for (int i = 0; i < lines.size(); i++) {
            String text = ignoreCase ? lines.get(i).toLowerCase(Locale.ROOT) : lines.get(i);
            if (text.contains(pattern) != (flags.indexOf("v") >= 0)) {
                line(out, (flags.indexOf("n") >= 0 ? (i + 1) + ":" : "") + lines.get(i));
            }
        }
        failed |= out.length() == before;
    }

    private void wc(List<String> args, @Nullable String input, StringBuilder out) throws Failure {
        StringBuilder flags = new StringBuilder();
        List<String> files = options(args, "lwc", flags);
        String text = source(files, input);
        long lines = text.chars().filter(c -> c == '\n').count();
        long words = TextCommands.words(text);
        List<Long> counts = new ArrayList<>();
        if (flags.isEmpty() || flags.indexOf("l") >= 0) {
            counts.add(lines);
        }
        if (flags.isEmpty() || flags.indexOf("w") >= 0) {
            counts.add(words);
        }
        if (flags.isEmpty() || flags.indexOf("c") >= 0) {
            counts.add((long) text.length());
        }
        String numbers = counts.stream().map(String::valueOf).collect(Collectors.joining(" "));
        line(out, files.isEmpty() ? numbers : numbers + " " + String.join(" ", files));
    }

    private void head(List<String> args, @Nullable String input, StringBuilder out) throws Failure {
        int count = 10;
        List<String> files = new ArrayList<>(args);
        if (!files.isEmpty() && files.getFirst().startsWith("-")) {
            String option = files.removeFirst();
            String number = option.equals("-n") ? files.isEmpty() ? "" : files.removeFirst()
                    : option.substring(option.startsWith("-n") ? 2 : 1);
            if (!TextCommands.isNumber(number)) {
                throw new Failure("invalid number of lines: '" + number + "'");
            }
            count = Integer.parseInt(number);
        }
        source(files, input).lines().limit(count).forEach(text -> line(out, text));
    }

    private void hostname(List<String> args, StringBuilder out) throws Failure {
        Target target = current();
        if (args.isEmpty()) {
            line(out, target.computer().hostname());
            return;
        }
        String name = args.getFirst();
        if (!ComputerBlockEntity.isValidHostname(name)) {
            throw new Failure("invalid host name: use a-z, 0-9 and '-' (16 at most, starting with a letter)");
        }
        if (!target.admin()) {
            throw new Failure("you must be root to change the host name");
        }
        if (lan.hosts().stream().anyMatch(host -> host.name().equals(name) && host.computer() != target.computer())) {
            throw new Failure("'" + name + "' is already in use on this network");
        }
        try {
            write(target, ComputerBlockEntity.HOSTNAME_FILE, name + "\n", false);
        } catch (FsException e) {
            throw new Failure(e.getMessage());
        }
        // The remote prompt shows the name it had when the session began
        if (session.stack.size() > 1) {
            var old = session.stack.removeLast();
            var renamed = new Session.Shellspace(old.disk, name);
            renamed.cwd = old.cwd;
            session.stack.add(renamed);
        }
    }

    private Lan.@Nullable Host self() {
        return lan.hostOf(current().computer());
    }

    private void ip(StringBuilder out) {
        line(out, "1: lo: <UP> inet 127.0.0.1/8");
        Lan.Host self = self();
        line(out, self == null ? "2: eth0: <NO-CARRIER> state DOWN" : "2: eth0: <UP> inet " + self.ip() + "/24");
        if (self != null) {
            line(out, "default via " + Lan.GATEWAY_IP + " dev eth0");
        }
    }

    private static boolean isSelfName(String name) {
        return name.equals("localhost") || name.equals("127.0.0.1");
    }

    /** A machine of the network that is up, or a failure saying why it cannot be reached. */
    private Lan.Host reach(String name) throws Failure {
        if (isSelfName(name)) {
            Lan.Host self = self();
            return self != null ? self : new Lan.Host("localhost", 0, current().computer());
        }
        if (!lan.online()) {
            throw new Failure(name + ": Network is unreachable");
        }
        Lan.Host host = lan.find(name).orElseThrow(() -> new Failure(name + ": Name or service not known"));
        if (!host.up()) {
            throw new Failure(name + ": Host is down");
        }
        return host;
    }

    private void ping(List<String> args, StringBuilder out) throws Failure {
        if (args.size() != 1) {
            throw new Failure("usage: ping host");
        }
        Lan.Host host = reach(args.getFirst());
        String ip = isSelfName(args.getFirst()) ? "127.0.0.1" : host.ip();
        traffic(host);
        line(out, "PING " + args.getFirst() + " (" + ip + ") 56 data bytes");
        for (int i = 1; i <= 3; i++) {
            line(out, "64 bytes from " + ip + ": icmp_seq=" + i + " ttl=64 time=0." + i + " ms");
        }
        line(out, "3 packets transmitted, 3 received, 0% packet loss");
    }

    private void requireNetwork() throws Failure {
        if (!lan.online()) {
            throw new Failure("Network is unreachable");
        }
    }

    private void arp(StringBuilder out) throws Failure {
        requireNetwork();
        line(out, String.format(Locale.ROOT, "%-12s %-17s %s", "Address", "Name", "State"));
        lan.hosts().stream().sorted(java.util.Comparator.comparingInt(Lan.Host::address)).forEach(host ->
                line(out, String.format(Locale.ROOT, "%-12s %-17s %s", host.ip(), host.name(), host.up() ? "up" : "down")));
    }

    private void nmap(List<String> args, StringBuilder out) throws Failure {
        requireNetwork();
        List<Lan.Host> hosts = args.isEmpty() ? lan.hosts().stream().filter(Lan.Host::up).toList()
                : List.of(reach(args.getFirst()));
        for (Lan.Host host : hosts) {
            line(out, "Nmap scan report for " + host.name() + " (" + host.ip() + ")");
            ComputerBlockEntity computer = host.computer();
            if (computer != null) {
                line(out, "  22/tcp " + (computer.sshEnabled() ? "open   " : "closed ") + "ssh");
                line(out, "  80/tcp " + (hasWeb(computer) ? "open   " : "closed ") + "http");
            }
        }
        line(out, "Nmap done: " + hosts.size() + " host(s) up");
    }

    static boolean hasWeb(ComputerBlockEntity computer) {
        return computer.disk().isFile(ComputerBlockEntity.WEB_ROOT + "/index.html");
    }

    /** Logging in on another machine, as this player. */
    private Target login(String name) throws Failure {
        Lan.Host host = reach(name);
        ComputerBlockEntity computer = host.computer();
        if (computer == null || !computer.sshEnabled()) {
            throw new Failure("connect to host " + name + " port 22: Connection refused");
        }
        if (!computer.allowsSsh(player)) {
            throw new Failure(player.getGameProfile().name() + "@" + name + ": Permission denied (publickey)");
        }
        return target(computer, computer == lan.local());
    }

    private static String withoutUser(String host) {
        return host.substring(host.indexOf('@') + 1);
    }

    private void ssh(List<String> args) throws Failure {
        if (args.size() != 1) {
            throw new Failure("usage: ssh host");
        }
        if (session.stack.size() > Session.MAX_HOPS) {
            throw new Failure("too many nested sessions");
        }
        String name = withoutUser(args.getFirst());
        requireNetwork();
        Target target = login(name);
        lan.byDisk(target.computer().diskId()).ifPresent(this::traffic);
        var space = new Session.Shellspace(target.computer().diskId(), target.computer().hostname());
        session.stack.add(space);
        terminal.add("Connected to " + space.name + ". Type 'exit' to close.");
    }

    private void exit() {
        if (session.stack.size() == 1) {
            fail("exit: not in a remote session");
            return;
        }
        terminal.add("Connection to " + session.stack.removeLast().name + " closed.");
    }

    /** One side of scp: "file" is here, "host:file" is on another machine, relative to its home. */
    private record Endpoint(Target target, String path) {
    }

    private Endpoint endpoint(String typed) throws Failure {
        int colon = typed.indexOf(':');
        if (colon < 0) {
            return new Endpoint(current(), path(typed));
        }
        Target target = login(withoutUser(typed.substring(0, colon)));
        return new Endpoint(target, VirtualFileSystem.normalize(VirtualFileSystem.HOME, typed.substring(colon + 1)));
    }

    private void scp(List<String> args) throws Failure {
        if (args.size() != 2) {
            throw new Failure("usage: scp [host:]file [host:]file");
        }
        Endpoint from = endpoint(args.get(0));
        Endpoint to = endpoint(args.get(1));
        String content;
        try {
            content = from.target().disk().read(from.path());
        } catch (FsException e) {
            throw new Failure(args.get(0) + ": " + (e.getMessage().equals("Is a directory") ? "not a regular file" : e.getMessage()));
        }
        String path = to.path();
        if (to.target().disk().isDirectory(path)) {
            path = VirtualFileSystem.normalize(path, VirtualFileSystem.name(from.path()));
        }
        try {
            write(to.target(), path, content, false);
        } catch (FsException e) {
            throw new Failure(args.get(1) + ": " + e.getMessage());
        }
        for (Endpoint end : List.of(from, to)) {
            lan.byDisk(end.target().computer().diskId()).ifPresent(this::traffic);
        }
        terminal.add(VirtualFileSystem.name(from.path()) + "    100%  " + content.length() + " bytes");
    }

    private void curl(List<String> args, StringBuilder out) throws Failure {
        if (args.size() != 1) {
            throw new Failure("usage: curl http://host/path");
        }
        WebAddress address = WebAddress.parse(args.getFirst());
        if (address == null) {
            throw new Failure("(3) URL rejected: Malformed input");
        }
        Lan.Host host;
        try {
            host = reach(address.host());
        } catch (Failure e) {
            throw new Failure("(7) " + e.getMessage());
        }
        traffic(host);
        if (host.isGateway()) {
            if (!address.path().equals("/")) {
                line(out, "404 Not Found");
                return;
            }
            line(out, "# Network portal");
            Portal.links(lan).forEach(text -> line(out, text));
            return;
        }
        ComputerBlockEntity computer = host.computer();
        if (computer == null || !hasWeb(computer)) {
            throw new Failure("(7) Failed to connect to " + address.host() + " port 80: Connection refused");
        }
        String file = address.file();
        if (file == null || !computer.disk().isFile(file)) {
            line(out, "404 Not Found");
            return;
        }
        try {
            out.append(computer.disk().read(file));
        } catch (FsException e) {
            throw new Failure(e.getMessage());
        }
    }

    private void sshd(List<String> args, StringBuilder out) throws Failure {
        Target target = current();
        ComputerBlockEntity computer = target.computer();
        String action = args.isEmpty() ? "status" : args.getFirst();
        if (action.equals("status")) {
            line(out, "sshd: " + (computer.sshEnabled() ? "active" : "inactive"));
            if (computer.owner() != null) {
                line(out, "owner: " + computer.ownerName());
            }
            try {
                String allowed = computer.disk().read(ComputerBlockEntity.AUTHORIZED_PLAYERS)
                        .lines().filter(name -> !name.isBlank()).collect(Collectors.joining(", "));
                line(out, "authorized players: " + (allowed.isEmpty() ? "(none)" : allowed));
            } catch (FsException e) {
                line(out, "authorized players: (none)");
            }
            return;
        }
        boolean access = action.equals("allow") || action.equals("deny");
        if (!access && !action.equals("on") && !action.equals("off") || args.size() != (access ? 2 : 1)) {
            throw new Failure("usage: sshd [status|on|off|allow player|deny player]");
        }
        if (!target.admin()) {
            throw new Failure("Permission denied");
        }
        try {
            if (!computer.disk().isDirectory("/etc/ssh")) {
                computer.disk().mkdir("/etc/ssh", true);
            }
            if (!access) {
                write(target, ComputerBlockEntity.SSHD_CONFIG, "enabled " + (action.equals("on") ? "yes" : "no") + "\n", false);
                return;
            }
            String name = args.get(1);
            if (!TextCommands.isPlayerName(name)) {
                throw new Failure("invalid player name");
            }
            List<String> names = new ArrayList<>();
            if (computer.disk().isFile(ComputerBlockEntity.AUTHORIZED_PLAYERS)) {
                computer.disk().read(ComputerBlockEntity.AUTHORIZED_PLAYERS).lines()
                        .filter(line -> !line.isBlank() && !line.strip().equalsIgnoreCase(name))
                        .forEach(names::add);
            }
            if (action.equals("allow")) {
                names.add(name);
            }
            write(target, ComputerBlockEntity.AUTHORIZED_PLAYERS, names.stream().map(line -> line + "\n").collect(Collectors.joining()), false);
        } catch (FsException e) {
            throw new Failure(e.getMessage());
        }
    }
}
