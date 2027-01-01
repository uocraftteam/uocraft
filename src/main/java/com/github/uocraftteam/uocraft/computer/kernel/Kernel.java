package com.github.uocraftteam.uocraft.computer.kernel;

import com.github.uocraftteam.uocraft.computer.Machine;
import com.github.uocraftteam.uocraft.computer.Limits;
import com.github.uocraftteam.uocraft.computer.ShellError;
import com.github.uocraftteam.uocraft.computer.User;
import com.github.uocraftteam.uocraft.computer.UserFiles;
import com.github.uocraftteam.uocraft.computer.shell.Node;
import com.github.uocraftteam.uocraft.computer.shell.ParseException;
import com.github.uocraftteam.uocraft.computer.shell.Parser;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * The process table of a simulated computer and its scheduler. It only advances when {@link #run} is called,
 * with a bound on the work it may do.
 */
public final class Kernel {
    public static final String BOOT_LOG = "/tmp/rc.log";
    private static final Logger LOGGER = LoggerFactory.getLogger(Kernel.class);

    private final Machine machine;
    private final Map<Integer, Proc> processes = new LinkedHashMap<>();
    private final Map<Integer, Terminal> terminals = new TreeMap<>();
    /** What each player has typed. */
    private final Map<UUID, List<String>> history = new HashMap<>();
    private int nextPid = 100;
    /** Never used again, so that a window does not end up showing another terminal. */
    private int nextTerminal = 1;
    private int rotation;
    /** Goes up every time something a player could be looking at changes. */
    private long revision;

    public Kernel(Machine machine) {
        this.machine = machine;
    }

    public Machine machine() {
        return machine;
    }

    public UserFiles files(User user) {
        return new UserFiles(machine, user);
    }

    public List<String> history(User user) {
        return user.id() == null ? List.of() : List.copyOf(history.getOrDefault(user.id(), List.of()));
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

    /** The ones a player has open on the computer itself. */
    public List<Terminal> terminals(User user) {
        return terminals.values().stream().filter(terminal -> !terminal.remote() && terminal.user.is(user)).toList();
    }

    public boolean mayKill(User user, Proc process) {
        return process.user.is(user) || machine.isAdmin(user);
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

    void remember(User user, String line) {
        if (line.isBlank() || user.id() == null) {
            return;
        }
        List<String> lines = history.computeIfAbsent(user.id(), id -> new ArrayList<>());
        if (!lines.isEmpty() && lines.getLast().equals(line)) {
            return;
        }
        lines.add(line);
        if (lines.size() > Limits.MAX_HISTORY) {
            lines.removeFirst();
        }
        changed();
    }

    private Proc newProcess(@Nullable Proc parent, String command, User user, int tty, boolean background) {
        if (processes.size() >= Limits.MAX_PROCESSES) {
            throw new ShellError("sh: fork: Resource temporarily unavailable");
        }
        String name = command.replace('\n', ' ');
        Proc process = new Proc(nextPid++, parent, name.length() > 64 ? name.substring(0, 61) + "..." : name, user, tty, background);
        processes.put(process.pid, process);
        changed();
        return process;
    }

    Proc spawn(@Nullable Proc parent, String command, boolean background, Node script, ShellState state, Io io) {
        Proc process = newProcess(parent, command, state.user, parent == null ? 0 : parent.tty, background);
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

    /** Opens a terminal with its shell, for somebody sitting at the computer. */
    public Terminal openTerminal(User user) {
        if (terminals(user).size() >= Limits.MAX_TERMINALS) {
            throw new ShellError("Too many terminals");
        }
        Terminal terminal = open(user, 0, null);
        terminal.write("Welcome to " + machine.hostname() + ". Type 'help' for the list of commands.\n");
        return terminal;
    }

    /** Opens a terminal for somebody who comes from another computer and sees it in {@code mirror}. */
    public Terminal openRemote(User user, int hops, Output mirror) {
        return open(user, hops, mirror);
    }

    private Terminal open(User user, int hops, @Nullable Output mirror) {
        if (processes.size() >= Limits.MAX_PROCESSES) {
            closeForgotten();
        }
        int id = nextTerminal;
        Proc shell = newProcess(null, "sh", user, id, false);
        nextTerminal++;
        Terminal terminal = new Terminal(id, user, hops, mirror, this::changed);
        terminal.shell = shell;
        Task task = new Task(shell);
        task.push(new ShellFrame(new ShellState(user), terminal));
        shell.tasks.add(task);
        terminals.put(id, terminal);
        return terminal;
    }

    /** Terminals that do nothing and whose player has left make room for others. */
    private void closeForgotten() {
        List.copyOf(terminals.values()).stream()
                .filter(terminal -> !terminal.remote() && !busy(terminal) && !machine.isWatching(terminal.user))
                .forEach(terminal -> closeTerminal(terminal.id()));
    }

    /**
     * Runs a command without a terminal, for somebody in another computer.
     *
     * @return its process
     */
    public Proc execute(User user, String command, Output out, Output err) throws ParseException {
        return spawn(null, command, false, Parser.parse(command), new ShellState(user), new Io(Input.of(""), out, err));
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

    private static boolean descends(Proc process, Proc ancestor) {
        for (Proc parent = process.parent; parent != null; parent = parent.parent) {
            if (parent == ancestor) {
                return true;
            }
            if (parent.job != 0) {
                return false; // A job of the interactive shell survives Ctrl+C
            }
        }
        return false;
    }

    /** Ctrl+C. */
    public void interrupt(int id) {
        Terminal terminal = terminals.get(id);
        if (terminal == null) {
            return;
        }
        Proc shell = terminal.shell;
        List<Proc> foreground = processes.values().stream()
                .filter(process -> process.job == 0 && descends(process, shell))
                .toList();
        // An ssh session sends it to the other computer
        if (Stream.concat(Stream.of(shell), foreground.stream())
                .flatMap(process -> process.tasks.stream())
                .anyMatch(task -> task.stack.peek() instanceof CommandFrame frame && frame.command().interrupt())) {
            return;
        }
        foreground.forEach(process -> end(process, 130));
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

    /** Stops everything and runs {@code /etc/rc.local} again, as after a restart. */
    public void boot() {
        List.copyOf(processes.values()).forEach(process -> end(process, 137));
        terminals.clear();
        changed();
        User user = machine.systemUser();
        UserFiles files = files(user);
        if (!files.isFile("/etc/rc.local")) {
            return;
        }
        Output log = text -> {
            try {
                String old = files.isFile(BOOT_LOG) ? files.read(BOOT_LOG) : "";
                String all = old + text;
                // Only the end is kept, so that a long running service does not fill the disk
                files.write(BOOT_LOG, all.length() > 2000 ? all.substring(all.length() - 2000) : all);
            } catch (ShellError ignored) {
                // A full disk loses the log
            }
        };
        try {
            if (files.isFile(BOOT_LOG)) {
                files.remove(BOOT_LOG, false);
            }
            Node.Seq script = Parser.parse(files.read("/etc/rc.local"));
            if (!script.items().isEmpty()) {
                ShellState state = new ShellState(user);
                state.scriptName = "/etc/rc.local";
                spawn(null, "sh /etc/rc.local", false, script, state, new Io(Input.of(""), log, log));
            }
        } catch (ParseException e) {
            log.write("/etc/rc.local: " + e.getMessage() + "\n");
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
            process.finished = true;
            end(process, process.tasks.getFirst().status);
        }
        return cost == Frame.BLOCKED ? cost : cost + task.extraCost;
    }
}
