package com.github.uocraftteam.uocraft.os;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.block.custom.ServerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Who is logged in where, and what they can ask for. It runs only on the server, which checks every request:
 * the client is never trusted. A session lasts while the screen is open.
 */
public final class OsSessions {
    /** Extra blocks past the reach of the player before a computer is too far. */
    private static final double REACH_BUFFER = 4.0;

    private static final class Session {
        final ServerPlayer player;
        final Consumer<OsReplyPayload> out;
        final ResourceKey<Level> dimension;
        final BlockPos computer;
        final int terminal;
        final long since;
        @Nullable ServerBlockEntity server;
        String user = "";
        String cwd = "/";
        long seenRevision;
        long windowStart;
        int requests;

        Session(ServerPlayer player, BlockPos computer, Consumer<OsReplyPayload> out, int terminal) {
            this.player = player;
            this.out = out;
            this.dimension = player.level().dimension();
            this.computer = computer.immutable();
            this.terminal = terminal;
            this.since = player.level().getOverworldClockTime();
        }

        void send(int kind, String target, String data, long number) {
            out.accept(new OsReplyPayload(computer, kind, target, data, number));
        }

        ServerLevel level() {
            return (ServerLevel) player.level();
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private OsSessions() {
    }

    /** Called when a player turns a computer on: their screen opens and they log in with {@link OsRequestPayload#HELLO}. */
    public static void open(ServerPlayer player, BlockPos computer, Consumer<OsReplyPayload> out) {
        Session current = SESSIONS.get(player.getUUID());
        if (current != null && current.player == player && current.computer.equals(computer)) {
            // A second click before the screen showed up: keep the session, or closing the first one would end it
            current.send(OsReplyPayload.OPEN, "", "", 0);
            return;
        }
        close(player);
        int terminal = 0;
        while (taken(terminal)) {
            terminal++;
        }
        Session session = new Session(player, computer, out, terminal);
        SESSIONS.put(player.getUUID(), session);
        session.send(OsReplyPayload.OPEN, "", "", 0);
    }

    private static boolean taken(int terminal) {
        return SESSIONS.values().stream().anyMatch(s -> s.terminal == terminal);
    }

    public static void close(ServerPlayer player) {
        SESSIONS.remove(player.getUUID());
    }

    public static void clear() {
        SESSIONS.clear();
    }

    private static boolean computerUsable(Session session) {
        ServerPlayer player = session.player;
        ServerLevel level = session.level();
        if (player.hasDisconnected() || !player.isAlive() || player.isSpectator()
                || !level.dimension().equals(session.dimension)
                || !level.isLoaded(session.computer)
                || !player.isWithinBlockInteractionRange(session.computer, REACH_BUFFER)) {
            return false;
        }
        var state = level.getBlockState(session.computer);
        return state.is(ModBlocks.COMPUTER) && ComputerBlock.isComplete(state);
    }

    /** The server this computer is wired to right now, or null without network. */
    private static @Nullable ServerBlockEntity server(Session session) {
        ServerLevel level = session.level();
        BlockPos pos = ComputerBlock.findServer(level, session.computer);
        return pos != null && level.getBlockEntity(pos) instanceof ServerBlockEntity server ? server : null;
    }

    public static String hostname(BlockPos pos) {
        return String.format("eii-%04x", Math.floorMod(Long.hashCode(pos.asLong() * 0x9E3779B97F4A7C15L), 0x10000));
    }

    private static void offline(Session session) {
        session.server = null;
        session.user = "";
        session.send(OsReplyPayload.OFFLINE, "", "", 0);
    }

    /** Logs the session into the server it is wired to, if it is not already. */
    private static boolean connect(Session session, boolean greet, String wantedDirectory) {
        ServerBlockEntity server = server(session);
        if (server == null) {
            offline(session);
            return false;
        }
        if (server == session.server && !greet) {
            return true;
        }
        String host = hostname(server.getBlockPos());
        try {
            ServerSystem system = server.mount();
            system.files().setTime(session.level().getOverworldClockTime());
            String user = system.login(session.player.getUUID(), session.player.getGameProfile().name(), host);
            if (server != session.server) {
                session.cwd = ServerSystem.home(user);
            }
            session.server = server;
            session.user = user;
            server.changed();
            // A screen that was closed and opened again goes back to where it was, if that is still a directory
            Node wanted = wantedDirectory.isEmpty() ? null : system.files().find(user, wantedDirectory);
            if (wanted != null && wanted.isDirectory() && system.files().can(user, wanted, 'x')) {
                session.cwd = FileSystem.absolute("/", wantedDirectory);
            }
            String motd = system.files().find(user, "/etc/motd") == null ? "" : system.files().read(user, "/etc/motd");
            session.send(OsReplyPayload.HELLO, user + "\n" + host + "\n" + ServerSystem.home(user) + "\n" + session.cwd,
                    motd, system.isAdmin(user) ? 1 : 0);
            return true;
        } catch (OsException e) {
            offline(session);
            session.send(OsReplyPayload.RESULT, "", e.getMessage(), 1);
            return false;
        }
    }

    /** Text from a client, without control characters or formatting codes. */
    private static String clean(String text, boolean lines) {
        StringBuilder clean = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 32 && c != 127 && c != '§' || lines && (c == '\n' || c == '\t')) {
                clean.append(c);
            }
        }
        return clean.toString();
    }

    /** Handles one request of a player, after checking that they are at the computer they claim. */
    public static void handle(ServerPlayer player, OsRequestPayload request) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || session.player != player || !session.computer.equals(request.computer())) {
            return;
        }
        if (request.op() == OsRequestPayload.CLOSE) {
            close(player);
            return;
        }
        long second = session.level().getGameTime() / 20;
        if (second != session.windowStart) {
            session.windowStart = second;
            session.requests = 0;
        }
        if (++session.requests > OsLimits.MAX_REQUESTS_PER_SECOND) {
            return;
        }
        if (!computerUsable(session)) {
            offline(session);
            close(player);
            return;
        }
        boolean hello = request.op() == OsRequestPayload.HELLO;
        if (!connect(session, hello, hello ? clean(request.data(), false) : "") || hello) {
            return;
        }

        ServerBlockEntity server = session.server;
        ServerSystem system = server.system();
        long time = session.level().getOverworldClockTime();
        system.files().setTime(time);
        long before = system.files().revision();
        run(session, system, request, time);
        if (system.files().revision() != before) {
            server.changed();
        }
    }

    private static void run(Session session, ServerSystem system, OsRequestPayload request, long time) {
        FileSystem files = system.files();
        String user = session.user;
        String path = FileSystem.absolute(session.cwd, clean(request.target(), false));
        switch (request.op()) {
            case OsRequestPayload.EXEC -> {
                Shell.Result result = new Shell(system, network(session), user, session.cwd, time)
                        .run(clean(request.data(), false));
                session.cwd = result.cwd();
                session.send(OsReplyPayload.TERM, result.cwd(), result.output(), result.clear() ? 1 : 0);
            }
            case OsRequestPayload.LIST -> {
                try {
                    StringBuilder entries = new StringBuilder();
                    files.list(user, path).forEach((name, node) -> entries
                            .append(node.isDirectory() ? 'd' : 'f').append('\t')
                            .append(node.permissions()).append('\t')
                            .append(node.owner()).append('\t')
                            .append(node.size()).append('\t')
                            .append(name).append('\n'));
                    session.send(OsReplyPayload.LIST, path, entries.toString(), 0);
                } catch (OsException e) {
                    session.send(OsReplyPayload.LIST_ERROR, path, e.getMessage(), 0);
                }
            }
            case OsRequestPayload.READ -> {
                try {
                    String content = files.read(user, path);
                    Node node = files.get(user, path);
                    session.send(OsReplyPayload.FILE, path, content,
                            node.revision() * 2 + (files.can(user, node, 'w') ? 1 : 0));
                } catch (OsException e) {
                    session.send(OsReplyPayload.FILE_ERROR, path, e.getMessage(), 0);
                }
            }
            case OsRequestPayload.STAT -> {
                Node node = files.find(user, path);
                session.send(OsReplyPayload.STAT, path, "", node == null ? 0 : node.revision());
            }
            case OsRequestPayload.SAVE -> {
                Node node = files.find(user, path);
                long current = node == null ? 0 : node.revision();
                if (request.number() >= 0 && request.number() != current) {
                    session.send(OsReplyPayload.CONFLICT, path, "", current);
                    return;
                }
                try {
                    files.write(user, path, clean(request.data(), true), false);
                    session.send(OsReplyPayload.SAVED, path, "", files.get(user, path).revision());
                } catch (OsException e) {
                    session.send(OsReplyPayload.FILE_ERROR, path, e.getMessage(), 0);
                }
            }
            case OsRequestPayload.MKDIR, OsRequestPayload.TOUCH, OsRequestPayload.DELETE -> {
                try {
                    if (request.op() == OsRequestPayload.DELETE) {
                        files.remove(user, path, true);
                    } else if (files.find(user, path) != null) {
                        throw new OsException("File exists");
                    } else if (request.op() == OsRequestPayload.MKDIR) {
                        files.mkdir(user, path);
                    } else {
                        files.touch(user, path);
                    }
                    session.send(OsReplyPayload.RESULT, "", "", 0);
                } catch (OsException e) {
                    session.send(OsReplyPayload.RESULT, "", FileSystem.nameOf(path) + ": " + e.getMessage(), 1);
                }
            }
            case OsRequestPayload.MAIL_READ -> sendMailbox(session, files);
            case OsRequestPayload.MAIL_CLEAR -> {
                try {
                    files.write(user, ServerSystem.mailbox(user), "", false);
                } catch (OsException e) {
                    session.send(OsReplyPayload.RESULT, "", e.getMessage(), 1);
                }
                sendMailbox(session, files);
            }
            case OsRequestPayload.MAIL_SEND, OsRequestPayload.SAY -> say(session, system, request, time);
            case OsRequestPayload.STATUS -> status(session, system);
            case OsRequestPayload.COMPLETE -> {
                String line = clean(request.data(), false);
                if (line.length() <= OsLimits.MAX_COMMAND) {
                    Shell.Completion completion = new Shell(system, network(session), user, session.cwd, time).complete(line);
                    session.send(OsReplyPayload.COMPLETE, line,
                            completion.addition() + "\n" + String.join("\n", completion.choices()), 0);
                }
            }
            case OsRequestPayload.MOVE, OsRequestPayload.COPY -> {
                String to = FileSystem.absolute(session.cwd, clean(request.data(), false));
                try {
                    if (files.find(user, to) != null) {
                        throw new OsException("File exists");
                    }
                    if (request.op() == OsRequestPayload.MOVE) {
                        files.move(user, path, to);
                    } else {
                        files.copy(user, path, to, true);
                    }
                    session.send(OsReplyPayload.RESULT, "", "", 0);
                } catch (OsException e) {
                    session.send(OsReplyPayload.RESULT, "", FileSystem.nameOf(to) + ": " + e.getMessage(), 1);
                }
            }
            case OsRequestPayload.TASKS -> sendTasks(session, system, time);
            case OsRequestPayload.TASK -> sendTask(session, system, (int) request.number(), time);
            case OsRequestPayload.TASK_ADD, OsRequestPayload.TASK_REMOVE, OsRequestPayload.TASK_SUBMIT,
                 OsRequestPayload.TASK_GRADE -> classroom(session, system, request, path, time);
            default -> {
            }
        }
    }

    private static void classroom(Session session, ServerSystem system, OsRequestPayload request, String path, long time) {
        String user = session.user;
        int id = (int) Math.max(0, Math.min(Integer.MAX_VALUE, request.number()));
        String error = "";
        try {
            switch (request.op()) {
                case OsRequestPayload.TASK_ADD -> Classroom.create(system, user, clean(request.target(), false),
                        Math.max(0, request.number()), clean(request.data(), true), time);
                case OsRequestPayload.TASK_REMOVE -> Classroom.remove(system, user, id);
                case OsRequestPayload.TASK_SUBMIT ->
                        Classroom.submit(system, user, id, system.files().read(user, path), time);
                default -> {
                    String student = clean(request.target(), false);
                    String[] grade = clean(request.data(), true).split("\n", 2);
                    if (Classroom.grade(system, user, id, student, grade[0], grade.length > 1 ? grade[1] : "", time)) {
                        network(session).mailArrived(user, student);
                    } else {
                        error = "Graded, but the mailbox of " + student + " is full";
                    }
                }
            }
        } catch (OsException e) {
            error = e.getMessage();
        }
        session.send(OsReplyPayload.RESULT, "", error, error.isEmpty() ? 0 : 1);
        if (request.op() == OsRequestPayload.TASK_SUBMIT || request.op() == OsRequestPayload.TASK_GRADE) {
            sendTask(session, system, id, time);
        } else {
            sendTasks(session, system, time);
        }
    }

    /** One line with role and day, then one per task: id, title, last day, closed, state. */
    private static void sendTasks(Session session, ServerSystem system, long time) {
        boolean teacher = Classroom.teaches(system, session.user);
        StringBuilder data = new StringBuilder(teacher ? "teacher" : "student").append('\t').append(Classroom.day(time))
                .append('\n');
        for (Classroom.Task task : Classroom.tasks(system)) {
            String state;
            if (teacher) {
                List<Classroom.Work> works = Classroom.works(system, task.id());
                state = works.stream().filter(Classroom.Work::submitted).count() + "/" + works.size();
            } else {
                Classroom.Work work = Classroom.work(system, task.id(), session.user);
                state = !work.grade().isEmpty() ? work.grade() : work.submitted() ? "in" : "";
            }
            data.append(task.id()).append('\t').append(task.title()).append('\t').append(task.deadline()).append('\t')
                    .append(task.closed(time) ? 1 : 0).append('\t').append(state).append('\n');
        }
        session.send(OsReplyPayload.TASKS, "", data.toString(), 0);
    }

    /**
     * Lines "title", "author", "deadline", "closed", "role" and "text" (one per line of the statement), then one
     * "work" per student the asker may see: name, handed in, grade, comment.
     */
    private static void sendTask(Session session, ServerSystem system, int id, long time) {
        try {
            Classroom.Task task = Classroom.task(system, id);
            boolean teacher = Classroom.teaches(system, session.user);
            StringBuilder data = new StringBuilder()
                    .append("title\t").append(task.title()).append('\n')
                    .append("author\t").append(task.author()).append('\n')
                    .append("deadline\t").append(task.deadline()).append('\n')
                    .append("closed\t").append(task.closed(time) ? 1 : 0).append('\n')
                    .append("role\t").append(teacher ? "teacher" : "student").append('\n');
            task.statement().lines().forEach(line -> data.append("text\t").append(line.replace('\t', ' ')).append('\n'));
            List<Classroom.Work> works = teacher ? Classroom.works(system, id)
                    : List.of(Classroom.work(system, id, session.user));
            for (Classroom.Work work : works) {
                data.append("work\t").append(work.student()).append('\t').append(work.submitted() ? 1 : 0).append('\t')
                        .append(work.grade()).append('\t').append(work.comment()).append('\n');
            }
            session.send(OsReplyPayload.TASK, "", data.toString(), id);
        } catch (OsException e) {
            session.send(OsReplyPayload.RESULT, "", e.getMessage(), 1);
            sendTasks(session, system, time);
        }
    }

    private static void sendMailbox(Session session, FileSystem files) {
        String mail = "";
        try {
            mail = files.read(session.user, ServerSystem.mailbox(session.user));
        } catch (OsException e) {
            session.send(OsReplyPayload.RESULT, "", e.getMessage(), 1);
        }
        session.send(OsReplyPayload.MAIL, "", mail, 0);
    }

    private static void say(Session session, ServerSystem system, OsRequestPayload request, long time) {
        String to = clean(request.target(), false);
        String text = clean(request.data(), request.op() == OsRequestPayload.MAIL_SEND);
        if (text.length() > OsLimits.MAX_MESSAGE) {
            text = text.substring(0, OsLimits.MAX_MESSAGE);
        }
        if (text.isBlank()) {
            return;
        }
        Shell.Network network = network(session);
        String error = "";
        if (request.op() == OsRequestPayload.MAIL_SEND) {
            try {
                system.sendMail(session.user, to, text, time);
                network.mailArrived(session.user, to);
            } catch (OsException e) {
                error = "mail: " + to + ": " + e.getMessage();
            }
        } else if (to.isEmpty()) {
            network.wall(session.user, text);
        } else if (!network.write(session.user, to, text)) {
            error = "write: " + to + " is not logged in";
        }
        session.send(OsReplyPayload.RESULT, "", error, error.isEmpty() ? 0 : 1);
    }

    private static void status(Session session, ServerSystem system) {
        StringBuilder status = new StringBuilder();
        status.append("host\t").append(hostname(session.server.getBlockPos())).append('\n');
        status.append("files\t").append(system.files().count()).append('\t').append(OsLimits.MAX_NODES).append('\n');
        status.append("chars\t").append(system.files().usedChars()).append('\t').append(OsLimits.MAX_TOTAL_CHARS).append('\n');
        for (String user : system.userNames()) {
            boolean online = peers(session).stream().anyMatch(s -> s.user.equals(user));
            status.append("user\t").append(user).append('\t').append(online ? 1 : 0)
                    .append('\t').append(system.isAdmin(user) ? 1 : 0).append('\n');
        }
        session.send(OsReplyPayload.STATUS, "", status.toString(), 0);
    }

    /** Drops the sessions that walked away, and tells those whose server or wire is gone. */
    private static void prune() {
        for (Session session : List.copyOf(SESSIONS.values())) {
            if (!computerUsable(session)) {
                offline(session);
                SESSIONS.remove(session.player.getUUID());
            } else if (session.server != null && (session.server.isRemoved()
                    || !session.level().getBlockState(session.computer).getValue(ComputerBlock.CONNECTED_TO_SERVER))) {
                // Only cheap checks here: which server it is gets looked up again on the next request
                offline(session);
            }
        }
    }

    /** The sessions on the same server, this one included. */
    private static List<Session> peers(Session session) {
        prune();
        List<Session> peers = new ArrayList<>();
        for (Session other : SESSIONS.values()) {
            if (other.server == session.server && other.server != null) {
                peers.add(other);
            }
        }
        peers.sort((a, b) -> Integer.compare(a.terminal, b.terminal));
        return peers;
    }

    private static Shell.Network network(Session session) {
        return new Shell.Network() {
            @Override
            public String hostname() {
                return OsSessions.hostname(session.server.getBlockPos());
            }

            @Override
            public List<String> who() {
                return peers(session).stream().map(s -> String.format("%-12s pts/%d  %s (%d, %d, %d)", s.user, s.terminal,
                        Shell.date(s.since), s.computer.getX(), s.computer.getY(), s.computer.getZ())).toList();
            }

            @Override
            public boolean write(String from, String user, String text) {
                List<Session> targets = peers(session).stream().filter(s -> s.user.equals(user)).toList();
                targets.forEach(s -> s.send(OsReplyPayload.NOTICE, from, text, OsReplyPayload.FROM_WRITE));
                return !targets.isEmpty();
            }

            @Override
            public void wall(String from, String text) {
                peers(session).forEach(s -> s.send(OsReplyPayload.NOTICE, from, text, OsReplyPayload.FROM_WALL));
            }

            @Override
            public void mailArrived(String from, String user) {
                peers(session).stream().filter(s -> s.user.equals(user))
                        .forEach(s -> s.send(OsReplyPayload.NOTICE, from, "", OsReplyPayload.NEW_MAIL));
            }
        };
    }

    /** Sends the news to open windows. Cheap: it only looks at the open sessions. */
    public static void tick(long gameTime) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        if (gameTime % 20 == 0) {
            prune();
        }
        if (gameTime % 5 == 0) {
            flush();
        }
    }

    /** Tells every session whose server changed since the last time. */
    public static void flush() {
        for (Session session : SESSIONS.values()) {
            if (session.server != null && !session.server.isRemoved()) {
                long revision = session.server.system().files().revision();
                if (revision != session.seenRevision) {
                    session.seenRevision = revision;
                    session.send(OsReplyPayload.CHANGED, "", "", 0);
                }
            }
        }
    }
}
