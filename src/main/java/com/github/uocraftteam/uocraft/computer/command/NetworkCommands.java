package com.github.uocraftteam.uocraft.computer.command;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.computer.Lan;
import com.github.uocraftteam.uocraft.computer.Limits;
import com.github.uocraftteam.uocraft.computer.Machine;
import com.github.uocraftteam.uocraft.computer.ShellError;
import com.github.uocraftteam.uocraft.computer.User;
import com.github.uocraftteam.uocraft.computer.UserFiles;
import com.github.uocraftteam.uocraft.computer.VirtualFileSystem;
import com.github.uocraftteam.uocraft.computer.WebAddress;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** What reaches other computers through the local network. */
final class NetworkCommands {
    private static final String UNREACHABLE = "Network is unreachable";

    private NetworkCommands() {
    }

    static void register() {
        Commands.add("hostname", NetworkCommands::hostname);
        Commands.add("ip", NetworkCommands::ip);
        Commands.add("ping", NetworkCommands::ping);
        Commands.add("arp", NetworkCommands::arp);
        Commands.add("hosts", context -> {
            network(context).computers().forEach(computer -> context.print(computer.hostname()));
            return 0;
        });
        Commands.add("nmap", NetworkCommands::nmap);
        Commands.add("scp", NetworkCommands::scp);
        Commands.add("curl", NetworkCommands::curl);
        Commands.add("sshd", NetworkCommands::sshd);
        Commands.add("send", NetworkCommands::send);
        Commands.stateful("recv", Receive::new);
        Commands.stateful("ssh", SshCommand::new);
    }

    static ShellError failure(Context context, String message) {
        return new ShellError(context.name() + ": " + message);
    }

    static ComputerBlockEntity computer(Context context) {
        if (context.machine() instanceof ComputerBlockEntity computer) {
            return computer;
        }
        throw failure(context, UNREACHABLE);
    }

    /** The network as it is now. Looking around takes longer the more blocks and computers it has. */
    static Lan scan(Context context) {
        Lan lan = computer(context).lan();
        context.task().charge(20 + lan.blocks() / 4 + 2 * lan.hosts().size());
        return lan;
    }

    static Lan network(Context context) {
        Lan lan = scan(context);
        if (!lan.online()) {
            throw failure(context, UNREACHABLE);
        }
        return lan;
    }

    private static boolean isSelfName(String name) {
        return name.equals("localhost") || name.equals("127.0.0.1");
    }

    /** A machine of the network that is up, or a failure saying why it cannot be reached. */
    private static Lan.Host reach(Context context, String name) {
        Lan lan = scan(context);
        if (isSelfName(name)) {
            Lan.Host self = lan.hostOf(lan.local());
            return self != null ? self : new Lan.Host("localhost", 0, lan.local());
        }
        if (!lan.online()) {
            throw new ShellError(name + ": " + UNREACHABLE);
        }
        Lan.Host host = lan.find(name).orElseThrow(() -> new ShellError(name + ": Name or service not known"));
        if (!host.up()) {
            throw new ShellError(name + ": Host is down");
        }
        return host;
    }

    private static Lan.Host reachOrFail(Context context, String name) {
        try {
            return reach(context, name);
        } catch (ShellError e) {
            throw failure(context, e.getMessage());
        }
    }

    /** A computer where this user may work, and who they are there. */
    record Login(ComputerBlockEntity computer, User user) {
    }

    static Login login(Context context, String typed) {
        String name = typed.substring(typed.indexOf('@') + 1);
        ComputerBlockEntity computer = reachOrFail(context, name).computer();
        if (computer == null || !computer.sshEnabled()) {
            throw failure(context, "connect to host " + name + " port 22: Connection refused");
        }
        if (!computer.allowsSsh(context.user())) {
            throw failure(context, context.user().name() + "@" + name + ": Permission denied (publickey)");
        }
        return new Login(computer, context.user().from(context.user().remote() || computer != context.machine()));
    }

    private static int hostname(Context context) {
        Machine machine = context.machine();
        if (context.arguments().isEmpty()) {
            context.print(machine.hostname());
            return 0;
        }
        String name = context.arguments().getFirst();
        if (!ComputerBlockEntity.isValidHostname(name)) {
            throw failure(context, "invalid host name: use a-z, 0-9 and '-' (16 at most, starting with a letter)");
        }
        if (!machine.isAdmin(context.user())) {
            throw failure(context, "you must be root to change the host name");
        }
        if (scan(context).hosts().stream().anyMatch(host -> host.name().equals(name) && host.computer() != machine && host.up())) {
            throw failure(context, "'" + name + "' is already in use on this network");
        }
        try {
            context.files().write(ComputerBlockEntity.HOSTNAME_FILE, name + "\n");
        } catch (ShellError e) {
            throw failure(context, e.getMessage());
        }
        context.kernel().changed();
        return 0;
    }

    private static int ip(Context context) {
        Lan lan = scan(context);
        Lan.Host self = lan.hostOf(lan.local());
        context.print("1: lo: <UP> inet 127.0.0.1/8");
        context.print(self == null ? "2: eth0: <NO-CARRIER> state DOWN" : "2: eth0: <UP> inet " + self.ip() + "/24");
        if (self != null) {
            context.print("default via " + Lan.GATEWAY_IP + " dev eth0");
        }
        return 0;
    }

    private static int ping(Context context) {
        if (context.arguments().size() != 1) {
            throw failure(context, "usage: ping host");
        }
        String name = context.arguments().getFirst();
        Lan.Host host = reachOrFail(context, name);
        String ip = isSelfName(name) ? "127.0.0.1" : host.ip();
        context.print("PING " + name + " (" + ip + ") 56 data bytes");
        for (int i = 1; i <= 3; i++) {
            context.print("64 bytes from " + ip + ": icmp_seq=" + i + " ttl=64 time=0." + i + " ms");
        }
        context.print("3 packets transmitted, 3 received, 0% packet loss");
        return 0;
    }

    private static int arp(Context context) {
        Lan lan = network(context);
        context.print(String.format(Locale.ROOT, "%-12s %-17s %s", "Address", "Name", "State"));
        lan.hosts().stream().sorted(Comparator.comparingInt(Lan.Host::address)).forEach(host ->
                context.print(String.format(Locale.ROOT, "%-12s %-17s %s", host.ip(), host.name(), host.up() ? "up" : "down")));
        return 0;
    }

    private static int nmap(Context context) {
        List<Lan.Host> hosts = context.arguments().isEmpty() ? network(context).hosts().stream().filter(Lan.Host::up).toList()
                : List.of(reachOrFail(context, context.arguments().getFirst()));
        for (Lan.Host host : hosts) {
            context.print("Nmap scan report for " + host.name() + " (" + host.ip() + ")");
            ComputerBlockEntity computer = host.computer();
            if (computer != null) {
                context.print("  22/tcp " + (computer.sshEnabled() ? "open   " : "closed ") + "ssh");
                context.print("  80/tcp " + (computer.hasWeb() ? "open   " : "closed ") + "http");
            }
        }
        context.print("Nmap done: " + hosts.size() + " host(s) up");
        return 0;
    }

    /** One side of scp: "file" is here, "host:file" is on another machine, relative to its home. */
    private record Endpoint(UserFiles files, String path) {
        static Endpoint of(Context context, String typed) {
            int colon = typed.indexOf(':');
            if (colon < 0) {
                return new Endpoint(context.files(), context.path(typed));
            }
            Login login = login(context, typed.substring(0, colon));
            String path = typed.substring(colon + 1);
            return new Endpoint(new UserFiles(login.computer(), login.user()),
                    UserFiles.resolve(UserFiles.HOME, path.isEmpty() ? "." : path));
        }
    }

    private static int scp(Context context) {
        List<String> arguments = context.arguments();
        if (arguments.size() != 2) {
            throw failure(context, "usage: scp [host:]file [host:]file");
        }
        Endpoint from = Endpoint.of(context, arguments.get(0));
        Endpoint to = Endpoint.of(context, arguments.get(1));
        String content;
        try {
            content = from.files().read(from.path());
        } catch (ShellError e) {
            throw failure(context, arguments.get(0) + ": "
                    + (e.getMessage().equals("Is a directory") ? "not a regular file" : e.getMessage()));
        }
        String path = to.files().isDirectory(to.path())
                ? VirtualFileSystem.normalize(to.path(), VirtualFileSystem.name(from.path())) : to.path();
        try {
            to.files().write(path, content);
        } catch (ShellError e) {
            throw failure(context, arguments.get(1) + ": " + e.getMessage());
        }
        context.print(VirtualFileSystem.name(from.path()) + "    100%  " + content.length() + " bytes");
        return 0;
    }

    private static int curl(Context context) {
        if (context.arguments().size() != 1) {
            throw failure(context, "usage: curl http://host/path");
        }
        WebAddress address = WebAddress.parse(context.arguments().getFirst());
        if (address == null) {
            throw failure(context, "(3) URL rejected: Malformed input");
        }
        Lan.Host host;
        try {
            host = reach(context, address.host());
        } catch (ShellError e) {
            throw failure(context, "(7) " + e.getMessage());
        }
        ComputerBlockEntity computer = host.computer();
        if (computer == null || !computer.hasWeb()) {
            throw failure(context, "(7) Failed to connect to " + address.host() + " port 80: Connection refused");
        }
        String file = address.file();
        if (!computer.disk().isFile(file)) {
            context.print("404 Not Found");
            return 22;
        }
        String page = new UserFiles(computer, context.user().from(true)).read(file);
        context.io().out().write(page.isEmpty() || page.endsWith("\n") ? page : page + "\n");
        return 0;
    }

    private static int sshd(Context context) {
        ComputerBlockEntity computer = computer(context);
        List<String> arguments = context.arguments();
        UserFiles files = context.files();
        List<String> players = files.isFile(ComputerBlockEntity.AUTHORIZED_PLAYERS)
                ? files.read(ComputerBlockEntity.AUTHORIZED_PLAYERS).lines().filter(line -> !line.isBlank()).toList()
                : List.of();
        String action = arguments.isEmpty() ? "status" : arguments.getFirst();
        if (action.equals("status")) {
            context.print("sshd: " + (computer.sshEnabled() ? "active" : "inactive"));
            if (computer.owner() != null) {
                context.print("owner: " + computer.ownerName());
            }
            context.print("authorized players: " + (players.isEmpty() ? "(none)" : String.join(", ", players)));
            return 0;
        }
        boolean access = action.equals("allow") || action.equals("deny");
        if (!access && !action.equals("on") && !action.equals("off") || arguments.size() != (access ? 2 : 1)) {
            throw failure(context, "usage: sshd [status|on|off|allow player|deny player]");
        }
        if (!computer.isAdmin(context.user())) {
            throw failure(context, "Permission denied");
        }
        try {
            files.mkdir("/etc/ssh", true);
            if (!access) {
                files.write(ComputerBlockEntity.SSHD_CONFIG, "enabled " + (action.equals("on") ? "yes" : "no") + "\n");
                return 0;
            }
            String name = arguments.get(1);
            if (!name.matches("[A-Za-z0-9_-]{1,32}")) {
                throw new ShellError("invalid player name");
            }
            List<String> names = new ArrayList<>(players);
            names.removeIf(line -> line.strip().equalsIgnoreCase(name));
            if (action.equals("allow")) {
                names.add(name);
            }
            files.write(ComputerBlockEntity.AUTHORIZED_PLAYERS,
                    names.stream().map(line -> line + "\n").collect(Collectors.joining()));
            return 0;
        } catch (ShellError e) {
            throw failure(context, e.getMessage());
        }
    }

    private static int port(Context context, String text) {
        try {
            int port = Integer.parseInt(text);
            if (port >= 1 && port <= 65535) {
                return port;
            }
        } catch (NumberFormatException ignored) {
            // Reported below
        }
        throw failure(context, text + ": invalid port");
    }

    private static int send(Context context) {
        List<String> arguments = context.arguments();
        if (arguments.size() < 3) {
            throw failure(context, "usage: send <host|all> <port> <text>");
        }
        String target = arguments.get(0);
        int port = port(context, arguments.get(1));
        String text = String.join(" ", arguments.subList(2, arguments.size()));
        if (text.length() > Limits.MAX_MESSAGE) {
            throw failure(context, "Message too long");
        }
        Machine.Message message = new Machine.Message(context.machine().hostname(), text);
        if (target.equals("all")) {
            // Whoever has a full queue misses it
            network(context).computers().stream()
                    .filter(computer -> computer != context.machine())
                    .forEach(computer -> computer.deliver(port, message));
            return 0;
        }
        ComputerBlockEntity computer = reachOrFail(context, target).computer();
        if (computer == null) {
            throw failure(context, target + ": Connection refused");
        }
        if (!computer.deliver(port, message)) {
            throw failure(context, target + ": Queue full");
        }
        return 0;
    }

    /** {@code recv [-s] [-t seconds] port} waits for a message. */
    private static final class Receive implements Command {
        private boolean parsed;
        private boolean sender;
        private long deadline = Long.MAX_VALUE;
        private int port;

        @Override
        public int step(Context context) {
            if (!parsed) {
                List<String> arguments = context.arguments();
                int i = 0;
                for (; i < arguments.size() && arguments.get(i).startsWith("-"); i++) {
                    if (arguments.get(i).equals("-s")) {
                        sender = true;
                    } else if (arguments.get(i).equals("-t") && i + 1 < arguments.size()) {
                        try {
                            double seconds = Math.clamp(Double.parseDouble(arguments.get(++i)), 0, 3600);
                            deadline = context.machine().time() + Math.round(seconds * 20);
                        } catch (NumberFormatException e) {
                            throw failure(context, "invalid timeout");
                        }
                    } else {
                        break;
                    }
                }
                if (i != arguments.size() - 1) {
                    throw failure(context, "usage: recv [-s] [-t seconds] <port>");
                }
                port = port(context, arguments.get(i));
                network(context);
                parsed = true;
            }
            if (!context.machine().online()) {
                throw failure(context, UNREACHABLE);
            }
            Machine.Message message = context.machine().receive(port);
            if (message == null) {
                return context.machine().time() >= deadline ? 1 : WAIT;
            }
            context.state().set("FROM", message.from());
            context.print(sender ? message.from() + ": " + message.text() : message.text());
            context.task().charge(10);
            return 0;
        }
    }
}
