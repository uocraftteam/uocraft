package com.github.uocraftteam.uocraft.computer.command;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.computer.Limits;
import com.github.uocraftteam.uocraft.computer.kernel.Input;
import com.github.uocraftteam.uocraft.computer.kernel.Proc;
import com.github.uocraftteam.uocraft.computer.kernel.Terminal;
import com.github.uocraftteam.uocraft.computer.shell.ParseException;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * {@code ssh host} opens a shell on another computer and passes on what is typed; {@code ssh host command} only runs
 * one command there. What runs there writes straight to the terminal here.
 */
final class SshCommand implements Command {
    /** How often the whole way to the other computer is checked, in ticks. */
    private static final int CHECK_PERIOD = 20;

    private @Nullable ComputerBlockEntity remote;
    private String host = "";
    private @Nullable Terminal session;
    private @Nullable Proc process;
    private boolean inputEnded;
    private long checked;

    @Override
    public int step(Context context) {
        if (remote == null) {
            connect(context);
            return AGAIN;
        }
        if (process != null && process.exit() != null) {
            return process.exit();
        }
        if (session != null && session.closed()) {
            context.print("Connection to " + host + (session.closedNormally() ? " closed." : " closed by remote host."));
            return session.closedNormally() ? 0 : 255;
        }
        if (!reachable(context)) {
            close();
            context.print("Connection to " + host + " closed by remote host.");
            return 255;
        }
        if (session != null && !inputEnded && session.accepts()) {
            String line = context.io().in().readSilently();
            if (line == Input.END) {
                // A terminal can go on after Ctrl+D; a file or a pipe is over
                inputEnded = !(context.io().in() instanceof Terminal);
                remote.kernel().endInput(session.id());
                return AGAIN;
            }
            if (line != Input.WAIT) {
                checked = 0;
                remote.kernel().type(session.id(), line);
                return AGAIN;
            }
        }
        remote.serverTick(); // In case nobody is near enough for the game to do it
        return WAIT;
    }

    private void connect(Context context) {
        List<String> arguments = context.arguments();
        if (arguments.isEmpty()) {
            throw NetworkCommands.failure(context, "usage: ssh host [command]");
        }
        Terminal here = context.kernel().terminal(context.task().process.tty);
        if (arguments.size() == 1 && here == null) {
            throw NetworkCommands.failure(context, "there is no terminal: use ssh host command");
        }
        if (here != null && here.hops >= Limits.MAX_HOPS) {
            throw NetworkCommands.failure(context, "too many nested sessions");
        }
        NetworkCommands.network(context);
        NetworkCommands.Login login = NetworkCommands.login(context, arguments.getFirst());
        ComputerBlockEntity computer = login.computer();
        computer.boot();
        host = computer.hostname();
        checked = context.machine().time();
        if (arguments.size() == 1) {
            context.print("Connected to " + host + ". Type 'exit' to close.");
            session = computer.kernel().openRemote(login.user(), here.hops + 1, context.io().out());
        } else {
            try {
                process = computer.kernel().execute(login.user(),
                        String.join(" ", arguments.subList(1, arguments.size())), context.io().out(), context.io().err());
            } catch (ParseException e) {
                throw NetworkCommands.failure(context, e.getMessage());
            }
        }
        remote = computer;
    }

    private boolean reachable(Context context) {
        if (remote.isRemoved() || !remote.online() || !context.machine().online() || !remote.allowsSsh(context.user())) {
            return false;
        }
        long now = context.machine().time();
        if (now - checked >= CHECK_PERIOD) {
            checked = now;
            return NetworkCommands.scan(context).byDisk(remote.diskId()).isPresent();
        }
        return true;
    }

    /** Ctrl+C is for what runs on the other side, not for the connection. */
    @Override
    public boolean interrupt() {
        if (remote == null || session == null || session.closed()) {
            return false;
        }
        remote.kernel().interrupt(session.id());
        return true;
    }

    @Override
    public void close() {
        if (remote != null && session != null && !session.closed()) {
            remote.kernel().closeTerminal(session.id());
        }
        if (remote != null && process != null && process.exit() == null) {
            remote.kernel().kill(process, 129);
        }
    }
}
