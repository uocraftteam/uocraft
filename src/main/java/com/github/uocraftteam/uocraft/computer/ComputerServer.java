package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.block.custom.ServerBlockEntity;
import com.github.uocraftteam.uocraft.computer.kernel.Kernel;
import com.github.uocraftteam.uocraft.computer.kernel.Proc;
import com.github.uocraftteam.uocraft.computer.kernel.Terminal;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The server side of the operating system. Nothing the client sends is trusted. */
@EventBusSubscriber(modid = Uocraft.MODID)
public final class ComputerServer {
    /** Requests of one player attended in a tick; the rest are dropped. */
    public static final int MAX_REQUESTS_PER_TICK = 8;
    /** Extra reach over the normal one, so that walking a step does not close the screen. */
    public static final double REACH_BUFFER = 4.0;

    private static final class PlayerState {
        private long tick = -1;
        private int requests;
    }

    private static final Map<UUID, PlayerState> PLAYERS = new HashMap<>();

    private ComputerServer() {
    }

    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(ComputerRequest.TYPE, ComputerRequest.STREAM_CODEC, (request, context) -> {
            if (context.player() instanceof ServerPlayer player && allow(player)) {
                ComputerReply reply = handle(player, request);
                if (reply != null) {
                    send(player, reply);
                }
            }
        });
        // The client registers what to do with these
        registrar.playToClient(ComputerReply.TYPE, ComputerReply.STREAM_CODEC);
        registrar.playToClient(ComputerState.TYPE, ComputerState.STREAM_CODEC);
    }

    @SubscribeEvent
    static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        PLAYERS.remove(event.getEntity().getUUID());
    }

    private static boolean allow(ServerPlayer player) {
        PlayerState state = PLAYERS.computeIfAbsent(player.getUUID(), id -> new PlayerState());
        long now = player.level().getGameTime();
        if (state.tick != now) {
            state.tick = now;
            state.requests = 0;
        }
        return ++state.requests <= MAX_REQUESTS_PER_TICK;
    }

    /** The computer at {@code pos}, if this player can be using it. */
    public static @Nullable ComputerBlockEntity usable(ServerPlayer player, BlockPos pos) {
        ServerLevel level = (ServerLevel) player.level();
        if (player.isSpectator() || !player.isAlive() || !player.isWithinBlockInteractionRange(pos, REACH_BUFFER)
                || !level.hasChunkAt(pos)) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ComputerBlock) || !ComputerBlock.isComplete(state)) {
            return null;
        }
        return level.getBlockEntity(pos) instanceof ComputerBlockEntity computer ? computer : null;
    }

    public static void open(ServerPlayer player, BlockPos pos) {
        ComputerBlockEntity computer = usable(player, pos);
        if (computer != null) {
            computer.watch(player);
            send(player, reply(computer, ComputerReply.Kind.OPEN, "", List.of(), ""));
            send(player, ComputerState.of(computer, computer.lan(), User.of(player)));
        }
    }

    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (!player.isFakePlayer()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public static ComputerReply notice(ComputerBlockEntity computer, String kind, String from, String text) {
        return reply(computer, ComputerReply.Kind.NOTICE, kind, List.of(from, text), "");
    }

    private static ComputerReply reply(ComputerBlockEntity computer, ComputerReply.Kind kind, String title,
                                       List<String> lines, String error) {
        Lan.Host self = computer.lan().hostOf(computer);
        return new ComputerReply(computer.getBlockPos(), kind, title, lines, error, computer.hostname(),
                self == null ? "" : self.ip());
    }

    /** Does what a request asks, or nothing (null) if it is not acceptable. */
    public static @Nullable ComputerReply handle(ServerPlayer player, ComputerRequest request) {
        ComputerBlockEntity computer = usable(player, request.pos());
        if (computer == null || request.argument().length() > ComputerRequest.MAX_ARGUMENT
                || request.data().length() > VirtualFileSystem.MAX_FILE_CHARS) {
            return null;
        }
        String argument = request.argument();
        User user = User.of(player);
        computer.boot();
        return switch (request.op()) {
            case LIST -> listing(computer, user, VirtualFileSystem.normalize("/", argument), "");
            case READ -> read(computer, user, VirtualFileSystem.normalize("/", argument));
            case WRITE, MAKE_DIRECTORY, CREATE_FILE, DELETE -> change(computer, user, request);
            case PAGE -> page(computer, argument);
            case NETWORK -> network(computer, user);
            case TERMINAL, INPUT, END_INPUT, INTERRUPT, CLOSE_TERMINAL, KILL -> run(computer, user, request);
            case SAY -> reply(computer, ComputerReply.Kind.SENT, argument, List.of(),
                    Messenger.chat(computer.lan(), user, argument.strip(), request.data()).key);
            case MAIL -> reply(computer, ComputerReply.Kind.SENT, argument, List.of(),
                    Messenger.mail(computer.lan(), user, argument.strip(), request.data()).key);
            case READ_MAIL, CLEAR_MAIL -> mailbox(computer, user, request.op() == ComputerRequest.Op.CLEAR_MAIL);
            case SERVER -> server(computer);
            case CLOSE -> {
                computer.stopWatching(player);
                yield null;
            }
        };
    }

    /** What is done with terminals and processes. Its result is seen in the {@link ComputerState}. */
    private static @Nullable ComputerReply run(ComputerBlockEntity computer, User user, ComputerRequest request) {
        Kernel kernel = computer.kernel();
        String line = VirtualFileSystem.clean(request.data()).replace('\n', ' ');
        if (line.length() > Limits.MAX_LINE) {
            return null;
        }
        if (request.op() == ComputerRequest.Op.TERMINAL) {
            try {
                Terminal terminal = kernel.openTerminal(user);
                if (!line.isBlank()) {
                    kernel.type(terminal.id(), line);
                }
            } catch (ShellError e) {
                return reply(computer, ComputerReply.Kind.FAILED, "", List.of(), e.getMessage());
            }
            return null;
        }
        int number;
        try {
            number = Integer.parseInt(request.argument());
        } catch (NumberFormatException e) {
            return null;
        }
        if (request.op() == ComputerRequest.Op.KILL) {
            Proc process = kernel.process(number);
            if (process != null && kernel.mayKill(user, process)) {
                kernel.kill(process, 137);
            }
            return null;
        }
        // Everybody has their own terminals
        if (kernel.terminals(user).stream().noneMatch(terminal -> terminal.id() == number)) {
            return null;
        }
        switch (request.op()) {
            case INPUT -> kernel.type(number, line);
            case END_INPUT -> kernel.endInput(number);
            case INTERRUPT -> kernel.interrupt(number);
            default -> kernel.closeTerminal(number);
        }
        return null;
    }

    private static ComputerReply mailbox(ComputerBlockEntity computer, User user, boolean clear) {
        ServerBlockEntity server = computer.lan().server();
        if (server == null) {
            return reply(computer, ComputerReply.Kind.MAILBOX, "", List.of(), "no_network");
        }
        server.mailboxes().join(user);
        if (clear) {
            server.mailboxes().clear(user);
        }
        return reply(computer, ComputerReply.Kind.MAILBOX, "", server.mailboxes().mail(user).stream()
                .map(mail -> mail.from() + "\t" + mail.date() + "\t" + mail.text()).toList(), "");
    }

    private static ComputerReply server(ComputerBlockEntity computer) {
        Lan lan = computer.lan();
        ServerBlockEntity server = lan.server();
        if (server == null) {
            return reply(computer, ComputerReply.Kind.SERVER, "", List.of(), "no_network");
        }
        List<String> lines = new ArrayList<>();
        var accounts = server.mailboxes().accounts();
        lines.add("server\t" + Lan.GATEWAY_IP);
        lines.add("blocks\t" + lan.blocks() + "\t" + NetworkGraph.MAX_BLOCKS);
        lines.add("computers\t" + lan.computers().size() + "\t" + (ServerBlockEntity.LAST_ADDRESS - ServerBlockEntity.FIRST_ADDRESS + 1));
        lines.add("mail\t" + accounts.stream().mapToInt(account -> account.mail().size()).sum()
                + "\t" + Math.max(1, accounts.size()) * Mailboxes.MAX_MAILS);
        List<Messenger.Online> online = Messenger.online(lan);
        for (Mailboxes.Account account : accounts) {
            String where = online.stream().filter(other -> other.player().getUUID().equals(account.id()))
                    .map(other -> other.computer().hostname()).findFirst().orElse("");
            lines.add("user\t" + account.name() + "\t" + where);
        }
        return reply(computer, ComputerReply.Kind.SERVER, "", lines, "");
    }

    private static ComputerReply listing(ComputerBlockEntity computer, User user, String path, String error) {
        UserFiles files = new UserFiles(computer, user);
        if (!files.isDirectory(path)) {
            path = files.isDirectory(UserFiles.HOME) ? UserFiles.HOME : "/";
        }
        List<String> lines = new ArrayList<>();
        for (String name : files.list(path)) {
            String child = VirtualFileSystem.normalize(path, name);
            lines.add(files.isDirectory(child) ? "d\t" + name : "f\t" + name + "\t" + files.read(child).length());
        }
        return reply(computer, ComputerReply.Kind.LISTING, path, lines, error);
    }

    private static ComputerReply read(ComputerBlockEntity computer, User user, String path) {
        try {
            return reply(computer, ComputerReply.Kind.FILE, path,
                    Arrays.asList(new UserFiles(computer, user).read(path).split("\n", -1)), "");
        } catch (ShellError e) {
            return reply(computer, ComputerReply.Kind.FILE, path, List.of(), e.getMessage());
        }
    }

    private static ComputerReply change(ComputerBlockEntity computer, User user, ComputerRequest request) {
        String path = VirtualFileSystem.normalize("/", request.argument());
        UserFiles files = new UserFiles(computer, user);
        String error = "";
        try {
            switch (request.op()) {
                case WRITE -> files.write(path, request.data());
                case MAKE_DIRECTORY -> files.mkdir(path, false);
                case CREATE_FILE -> {
                    if (files.exists(path)) {
                        throw new ShellError("File exists");
                    }
                    files.write(path, "");
                }
                default -> files.remove(path, true);
            }
        } catch (ShellError e) {
            error = e.getMessage();
        }
        return request.op() == ComputerRequest.Op.WRITE
                ? reply(computer, ComputerReply.Kind.SAVED, path, List.of(), error)
                : listing(computer, user, VirtualFileSystem.parent(path), error);
    }

    /** A page of a computer of the network. The errors are keys that the client translates. */
    private static ComputerReply page(ComputerBlockEntity computer, String url) {
        WebAddress address = WebAddress.parse(url);
        if (address == null) {
            return reply(computer, ComputerReply.Kind.PAGE, url, List.of(), "unknown_host");
        }
        Lan lan = computer.lan();
        ComputerBlockEntity target = null;
        String error = "";
        if (address.host().equals("localhost") || address.host().equals(computer.hostname()) && !lan.online()) {
            target = computer;
        } else if (!lan.online()) {
            error = "no_network";
        } else {
            var host = lan.find(address.host());
            if (host.isEmpty()) {
                error = "unknown_host";
            } else if (!host.get().up()) {
                error = "host_down";
            } else if ((target = host.get().computer()) == null) {
                error = "refused";
            }
        }
        List<String> lines = List.of();
        if (target != null) {
            if (!target.hasWeb()) {
                error = "refused";
            } else {
                try {
                    lines = target.disk().read(address.file()).lines().toList();
                } catch (FsException e) {
                    error = "not_found";
                }
            }
        }
        return reply(computer, ComputerReply.Kind.PAGE, address.toString(), lines, error);
    }

    private static ComputerReply network(ComputerBlockEntity computer, User user) {
        Lan lan = computer.lan();
        List<String> lines = lan.hosts().stream()
                .sorted(java.util.Comparator.comparingInt(Lan.Host::address))
                .map(host -> {
                    ComputerBlockEntity machine = host.computer();
                    String flags = "";
                    if (machine != null) {
                        flags += machine == computer ? "self," : "";
                        flags += machine.hasWeb() ? "web," : "";
                        flags += machine != computer && machine.allowsSsh(user) ? "ssh," : "";
                    }
                    return host.ip() + "\t" + host.name() + "\t" + (host.isGateway() ? "server" : "computer")
                            + "\t" + (host.up() ? "up" : "down") + "\t" + flags;
                })
                .toList();
        return reply(computer, ComputerReply.Kind.NETWORK, "", lines, lan.online() ? "" : "no_network");
    }
}
