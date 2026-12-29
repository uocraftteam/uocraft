package com.github.uocraftteam.uocraft.os.kernel;

import com.github.uocraftteam.uocraft.os.Host;
import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.ShellError;
import com.github.uocraftteam.uocraft.os.command.Commands;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.github.uocraftteam.uocraft.os.shell.Node;
import com.github.uocraftteam.uocraft.os.shell.ParseException;
import com.github.uocraftteam.uocraft.os.shell.Parser;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * The process table of a simulated computer and its scheduler. It only advances when {@link #run} is called,
 * with a bound on the work it may do.
 */
public final class Kernel {
    public static final String BOOT_LOG = "/tmp/rc.log";
    private static final Logger LOGGER = LoggerFactory.getLogger(Kernel.class);

    private final Host host;
    private final FileSystem files;
    private final Map<Integer, Proc> processes = new LinkedHashMap<>();
    private final Map<Integer, Terminal> terminals = new TreeMap<>();
    private final List<String> history;
    private int nextPid = 100;
    private int rotation;
    /** Goes up every time something a player could be looking at changes. */
    private long revision;

    private final Cron cron = new Cron();

    public Kernel(Host host, FileSystem files, List<String> history) {
        this.host = host;
        this.files = files;
        this.history = history;
    }

    public Host host() {
        return host;
    }

    public FileSystem files() {
        return files;
    }

    public List<String> history() {
        return history;
    }

    public long revision() {
        return revision;
    }

    public void changed() {
        revision++;
    }

    public boolean idle() {
        return processes.isEmpty();
    }

    public List<Proc> processes() {
        return List.copyOf(processes.values());
    }

    public List<Terminal> terminals() {
        return List.copyOf(terminals.values());
    }

    public @Nullable Terminal terminal(int id) {
        return terminals.get(id);
    }

    /** Whether the terminal is running something besides its shell. */
    public boolean busy(Terminal terminal) {
        return terminal.shell.tasks.stream().anyMatch(task -> !(task.stack.peek() instanceof ShellFrame) && !task.done());
    }

    public String cwd(Terminal terminal) {
        return shellFrame(terminal.shell).state.cwd;
    }

    private static ShellFrame shellFrame(Proc shell) {
        return (ShellFrame) shell.tasks.getFirst().stack.peekLast();
    }

    public void remember(String line) {
        if (line.isBlank() || !history.isEmpty() && history.getLast().equals(line)) {
            return;
        }
        history.add(line);
        if (history.size() > Limits.MAX_HISTORY) {
            history.removeFirst();
        }
        changed();
    }

    private Proc newProcess(@Nullable Proc parent, String command, int tty, boolean background) {
        if (processes.size() >= Limits.MAX_PROCESSES) {
            throw new ShellError("sh: fork: Resource temporarily unavailable");
        }
        String name = command.replace('\n', ' ');
        Proc process = new Proc(nextPid++, parent, name.length() > 64 ? name.substring(0, 61) + "..." : name, tty, background);
        process.detached = parent != null && parent.detached;
        processes.put(process.pid, process);
        changed();
        return process;
    }

    Proc spawn(@Nullable Proc parent, String command, boolean background, Node script, ShellState state, Io io) {
        Proc process = newProcess(parent, command, parent == null ? 0 : parent.tty, background);
        Task task = new Task(process);
        task.push(Frames.of(script, state, io));
        process.tasks.add(task);
        return process;
    }

    void background(Task task, ShellState state, Io io, Node.Item item) {
        try {
            // A background command never reads what is typed
            Proc process = spawn(task.process, item.text(), true, item.node(), state.copy(), io.withIn(Input.of("")));
            state.lastBackground = process.pid;
            state.status = 0;
            boolean interactive = task.stack.peekLast() instanceof ShellFrame;
            if (interactive) {
                int job = 1;
                while (job(task.process, job) != null) {
                    job++;
                }
                process.job = job;
                process.detached = true;
                io.err().write("[" + job + "] " + process.pid + "\n");
            }
        } catch (ShellError e) {
            io.err().write(e.getMessage() + "\n");
            state.status = 1;
        }
    }

    public @Nullable Proc job(Proc shell, int number) {
        return processes.values().stream()
                .filter(process -> process.parent == shell && process.job == number)
                .findFirst().orElse(null);
    }

    public @Nullable Proc process(int pid) {
        return processes.get(pid);
    }

    void checkTasks(Proc process, int more) {
        if (process.tasks.size() + more > Limits.MAX_PIPELINE * 2) {
            throw new ShellError("sh: fork: Resource temporarily unavailable");
        }
    }

    /** Leaves the current subshell or, outside one, ends the task. */
    void exit(Task task, int status) {
        if (task.stack.stream().anyMatch(frame -> frame instanceof SubshellFrame)) {
            while (!(task.stack.peek() instanceof SubshellFrame)) {
                task.stack.pop().abort(task);
            }
            SubshellFrame subshell = (SubshellFrame) task.stack.peek();
            if (subshell.child != null) {
                subshell.child.status = status;
            }
        } else {
            task.abort(status);
        }
    }

    /** Opens a terminal with its shell. */
    public Terminal openTerminal() {
        int id = 1;
        while (terminals.containsKey(id)) {
            id++;
        }
        if (id > Limits.MAX_TERMINALS) {
            throw new ShellError("Too many terminals");
        }
        Proc shell = newProcess(null, "sh", id, false);
        Terminal terminal = new Terminal(id, this::changed);
        terminal.shell = shell;
        Task task = new Task(shell);
        task.push(new ShellFrame(new ShellState(), terminal));
        shell.tasks.add(task);
        terminals.put(id, terminal);
        terminal.write("Welcome to " + host.hostname() + ". Type 'help' for the list of commands.\n");
        return terminal;
    }

    public void closeTerminal(int id) {
        Terminal terminal = terminals.remove(id);
        if (terminal != null) {
            kill(terminal.shell, 129);
            changed();
        }
    }

    public void type(int id, String line) {
        Terminal terminal = terminals.get(id);
        if (terminal != null) {
            terminal.type(line);
        }
    }

    public void endInput(int id) {
        Terminal terminal = terminals.get(id);
        if (terminal != null) {
            terminal.endInput();
        }
    }

    /** Ctrl+C. */
    public void interrupt(int id) {
        Terminal terminal = terminals.get(id);
        if (terminal == null) {
            return;
        }
        Proc shell = terminal.shell;
        // Also what a finished script left behind in this terminal
        processes.values().stream()
                .filter(process -> process.tty == id && process != shell && !process.detached)
                .toList()
                .forEach(process -> end(process, 130));
        Task task = shell.tasks.getFirst();
        ShellFrame frame = shellFrame(shell);
        while (task.stack.peek() != frame) {
            task.stack.pop().abort(task);
        }
        frame.reset();
        frame.state.status = 130;
        terminal.discardInput();
        terminal.write("^C\n");
    }

    /** Kills a process and the ones it was waiting for. */
    public void kill(Proc process, int status) {
        if (process.exit != null) {
            return;
        }
        processes.values().stream()
                .filter(child -> child.parent == process && !child.background)
                .toList()
                .forEach(child -> kill(child, status));
        end(process, status);
    }

    private void end(Proc process, int status) {
        if (process.exit != null) {
            return;
        }
        process.exit = status;
        List<Task> tasks = List.copyOf(process.tasks);
        tasks.forEach(task -> task.abort(status));
        processes.remove(process.pid);
        terminals.values().removeIf(terminal -> terminal.shell == process);
        processes.values().forEach(child -> {
            if (child.parent == process) {
                child.parent = null; // Orphans go on by themselves
            }
        });
        if (process.job != 0) {
            Terminal terminal = terminals.get(process.tty);
            if (terminal != null) {
                terminal.write("[" + process.job + "]+ " + (status == 0 ? "Done" : "Exit " + status) + "  " + process.command + "\n");
            }
        }
        changed();
    }

    public void clear(Terminal terminal) {
        terminal.clear();
    }

    /** Ctrl+L: an idle shell shows its prompt again. */
    public void clearScreen(Terminal terminal) {
        terminal.clear();
        ShellFrame shell = shellFrame(terminal.shell);
        if (!busy(terminal) && shell.atPrompt()) {
            terminal.write(shell.prompt(this));
        }
    }

    /** Starts what {@code /etc/crontab} says is due. Called once per tick. */
    public void cron() {
        cron.tick(this);
    }

    /** Runs a line of the crontab, unless the previous run is still going. */
    @Nullable Proc scheduled(Node script, String command, Output log) {
        try {
            ShellState state = new ShellState();
            state.scriptName = "crontab";
            return spawn(null, "cron: " + command, false, script, state, new Io(Input.of(""), log, log));
        } catch (ShellError e) {
            log.write(e.getMessage() + "\n");
            return null;
        }
    }

    /** A file that only keeps its last part, so that a long running service does not fill the disk. */
    Output log(String path) {
        return text -> {
            try {
                String old = files.isFile(path) ? files.read(path) : "";
                String all = old + text;
                files.write(path, all.length() > 2000 ? all.substring(all.length() - 2000) : all);
            } catch (ShellError ignored) {
                // A full disk loses the log
            }
        };
    }

    /**
     * What Tab offers for a typed line: the candidates for its last word, as the whole line with it completed.
     * The first one is a command, the others are paths.
     */
    public List<String> complete(int id, String line) {
        Terminal terminal = terminals.get(id);
        // Every candidate repeats the line, so with a very long one they would not fit in a packet
        if (terminal == null || line.length() > Limits.MAX_COMPLETED_LINE) {
            return List.of();
        }
        int start = line.length();
        while (start > 0 && " \t;|&<>()".indexOf(line.charAt(start - 1)) < 0) {
            start--;
        }
        String word = line.substring(start);
        String before = line.substring(0, start).stripTrailing();
        boolean command = before.isEmpty() || ";|&(".indexOf(before.charAt(before.length() - 1)) >= 0;
        TreeSet<String> found = new TreeSet<>();
        ShellState state = shellFrame(terminal.shell).state;
        if (command && word.indexOf('/') < 0) {
            Stream.of(Commands.names().stream(), Stream.of("exit", "source", "sh", "return", "local"),
                            state.functionNames().stream(), programs(state).stream())
                    .flatMap(names -> names)
                    .filter(name -> name.startsWith(word))
                    .forEach(name -> found.add(name + " "));
        } else {
            int slash = word.lastIndexOf('/');
            String directory = slash < 0 ? "" : word.substring(0, slash + 1);
            String prefix = word.substring(slash + 1);
            try {
                String path = directory.isEmpty() ? state.cwd : FileSystem.resolve(state.cwd, directory);
                String base = path.equals("/") ? "/" : path + "/";
                for (String name : files.list(path)) {
                    if (name.startsWith(prefix) && (!name.startsWith(".") || prefix.startsWith("."))) {
                        found.add(directory + name + (files.isDirectory(base + name) ? "/" : " "));
                    }
                }
            } catch (ShellError ignored) {
                // Not a directory: nothing to offer
            }
        }
        String head = line.substring(0, start);
        return found.stream().limit(Limits.MAX_COMPLETIONS).map(candidate -> head + candidate).toList();
    }

    private List<String> programs(ShellState state) {
        List<String> names = new ArrayList<>();
        String path = state.variable("PATH");
        for (String directory : path == null ? new String[0] : path.split(":", 8)) {
            if (directory.startsWith("/") && files.isDirectory(directory)) {
                files.list(directory).forEach(name ->
                        names.add(name.endsWith(".sh") ? name.substring(0, name.length() - 3) : name));
            }
        }
        return names;
    }

    /** Stops everything and runs {@code /etc/rc.local} again, as after a restart. */
    public void boot() {
        List.copyOf(processes.values()).forEach(process -> end(process, 137));
        terminals.clear();
        changed();
        if (!files.isFile("/etc/rc.local")) {
            return;
        }
        Output log = log(BOOT_LOG);
        try {
            if (files.isFile(BOOT_LOG)) {
                files.remove(BOOT_LOG);
            }
            Node.Seq script = Parser.parse(files.read("/etc/rc.local"));
            if (!script.items().isEmpty()) {
                ShellState state = new ShellState();
                state.scriptName = "/etc/rc.local";
                spawn(null, "sh /etc/rc.local", false, script, state, new Io(Input.of(""), log, log));
            }
        } catch (ParseException e) {
            log.write("/etc/rc.local: line " + e.line() + ": " + e.getMessage() + "\n");
        } catch (ShellError e) {
            log.write(e.getMessage() + "\n");
        }
    }

    /**
     * Gives the processes turns until all of them wait or the budget is spent.
     *
     * @return the work done
     */
    public int run(int budget) {
        int used = 0;
        boolean progress = true;
        while (used < budget && progress) {
            progress = false;
            List<Task> tasks = new ArrayList<>();
            processes.values().forEach(process -> tasks.addAll(process.tasks));
            if (tasks.isEmpty()) {
                break;
            }
            int first = Math.floorMod(rotation++, tasks.size());
            for (int i = 0; i < tasks.size() && used < budget; i++) {
                Task task = tasks.get((first + i) % tasks.size());
                for (int slice = 0; slice < Limits.TASK_SLICE && used < budget && !task.done(); slice++) {
                    int cost = step(task);
                    if (cost == Frame.BLOCKED) {
                        break;
                    }
                    used += cost;
                    progress = true;
                }
            }
        }
        return used;
    }

    private int step(Task task) {
        Proc process = task.process;
        Frame frame = task.stack.peek();
        task.extraCost = 0;
        int cost;
        try {
            cost = frame.step(this, task);
        } catch (ShellError e) {
            // Out of some limit: the process dies, and an interactive shell goes back to its prompt
            try {
                frame.io.err().write(e.getMessage() + "\n");
            } catch (ShellError ignored) {
                // Where errors go is what failed
            }
            if (process.tty != 0 && terminals.containsKey(process.tty) && terminals.get(process.tty).shell == process
                    && task == process.tasks.getFirst()) {
                ShellFrame shell = shellFrame(process);
                while (task.stack.peek() != shell) {
                    task.stack.pop().abort(task);
                }
                shell.reset();
                shell.state.status = 1;
            } else {
                task.abort(2);
            }
            cost = 10;
        } catch (RuntimeException | StackOverflowError e) {
            LOGGER.error("Simulated process '{}' failed", process.command, e);
            end(process, 139);
            return 10;
        }
        if (process.exit == null && !process.tasks.isEmpty() && process.tasks.getFirst().done()) {
            end(process, process.tasks.getFirst().status);
        }
        return cost == Frame.BLOCKED ? cost : cost + task.extraCost;
    }
}
