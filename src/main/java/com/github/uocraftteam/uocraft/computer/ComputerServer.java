package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import net.minecraft.core.BlockPos;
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
import java.util.stream.Collectors;

/** The server side of the operating system. Nothing the client sends is trusted. */
@EventBusSubscriber(modid = Uocraft.MODID)
public final class ComputerServer {
    /** Requests of one player attended in a tick; the rest are dropped. */
    public static final int MAX_REQUESTS_PER_TICK = 16;
    /** Extra reach over the normal one, so that walking a step does not close the screen. */
    public static final double REACH_BUFFER = 4.0;
    public static final int MAX_BOOKMARKS = 20;
    public static final String BOOKMARKS_FILE = VirtualFileSystem.HOME + "/.bookmarks";

    private static final class PlayerState {
        private Session session;
        private long tick = -1;
        private int requests;

        private PlayerState(Session session) {
            this.session = session;
        }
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
                    PacketDistributor.sendToPlayer(player, reply);
                }
            }
        });
        // The client registers what to do with the replies
        registrar.playToClient(ComputerReply.TYPE, ComputerReply.STREAM_CODEC);
    }

    @SubscribeEvent
    static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        PLAYERS.remove(event.getEntity().getUUID());
    }

    private static PlayerState state(ServerPlayer player, BlockPos pos) {
        PlayerState state = PLAYERS.computeIfAbsent(player.getUUID(), id -> new PlayerState(new Session(pos)));
        if (!state.session.pos().equals(pos)) {
            state.session = new Session(pos);
        }
        return state;
    }

    private static boolean allow(ServerPlayer player) {
        PlayerState state = PLAYERS.get(player.getUUID());
        if (state == null) {
            return true;
        }
        long now = player.level().getGameTime();
        if (state.tick != now) {
            state.tick = now;
            state.requests = 0;
        }
        return ++state.requests <= MAX_REQUESTS_PER_TICK;
    }

    /** The computer at {@code pos}, if this player can be using it. */
    private static @Nullable ComputerBlockEntity usable(ServerPlayer player, BlockPos pos) {
        ServerLevel level = (ServerLevel) player.level();
        if (player.isSpectator() || !player.isAlive() || !player.isWithinBlockInteractionRange(pos, REACH_BUFFER)
                || !level.hasChunkAt(pos)) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ComputerBlock) || !ComputerBlock.isComplete(state)) {
            return null;
        }
        if (!(level.getBlockEntity(pos) instanceof ComputerBlockEntity computer)) {
            return null;
        }
        if (computer.owner() == null) {
            computer.setOwner(player); // Placed by a command or by the world: whoever uses it first keeps it
        }
        return computer;
    }

    /** Tells whoever has a computer open that a message has arrived to it. */
    static void notifyViewers(ComputerBlockEntity computer, String from, String text) {
        ServerLevel level = (ServerLevel) computer.getLevel();
        PLAYERS.forEach((id, state) -> {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null && player.level() == level && state.session.pos().equals(computer.getBlockPos())
                    && usable(player, computer.getBlockPos()) != null) {
                PacketDistributor.sendToPlayer(player, reply(computer, ComputerReply.Kind.NOTIFY, from, List.of(text), ""));
            }
        });
    }

    public static void open(ServerPlayer player, BlockPos pos) {
        ComputerBlockEntity computer = usable(player, pos);
        if (computer != null) {
            Session session = new Session(pos);
            state(player, pos).session = session;
            PacketDistributor.sendToPlayer(player, reply(computer, ComputerReply.Kind.OPEN,
                    Shell.prompt(player, session, computer), List.of(String.valueOf(Chat.unread(computer))), ""));
        }
    }

    private static ComputerReply reply(ComputerBlockEntity computer, ComputerReply.Kind kind, String title,
                                       List<String> lines, String error) {
        Lan.Host self = Lan.from((ServerLevel) computer.getLevel(), computer).hostOf(computer);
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
        return switch (request.op()) {
            case COMMAND -> command(player, computer, argument);
            case LIST -> listing(computer, VirtualFileSystem.normalize("/", argument), "");
            case READ -> read(computer, VirtualFileSystem.normalize("/", argument));
            case WRITE, MAKE_DIRECTORY, CREATE_FILE, DELETE -> change(player, computer, request);
            case PAGE -> page(player, computer, argument);
            case NETWORK -> network(player, computer);
            case COMPLETE -> complete(player, computer, argument);
            case MOVE, COPY -> transfer(player, computer, request);
            case BOOKMARKS -> bookmarks(computer, "");
            case BOOKMARK -> bookmark(computer, argument);
            case CHAT_OPEN -> {
                Chat.markRead(computer);
                yield chat(computer, "");
            }
            case CHAT_SEND -> {
                String error = Chat.send(player, Lan.from((ServerLevel) player.level(), computer), computer, argument,
                        request.data());
                yield chat(computer, error == null ? "" : error);
            }
            case MESG -> mesg(player, computer, argument);
        };
    }

    private static ComputerReply command(ServerPlayer player, ComputerBlockEntity computer, String line) {
        Session session = state(player, computer.getBlockPos()).session;
        Shell.Result result = Shell.run(player, session, computer, line);
        return reply(computer, result.clear() ? ComputerReply.Kind.CLEAR : ComputerReply.Kind.OUTPUT,
                Shell.prompt(player, session, computer), result.lines(), "");
    }

    private static ComputerReply listing(ComputerBlockEntity computer, String path, String error) {
        VirtualFileSystem disk = computer.disk();
        if (!disk.isDirectory(path)) {
            path = VirtualFileSystem.HOME;
        }
        List<String> lines = new ArrayList<>();
        try {
            for (String name : disk.list(path)) {
                String child = VirtualFileSystem.normalize(path, name);
                lines.add(disk.isDirectory(child) ? "d\t" + name : "f\t" + name + "\t" + disk.read(child).length());
            }
        } catch (FsException e) {
            error = e.getMessage();
        }
        return reply(computer, ComputerReply.Kind.LISTING, path, lines, error);
    }

    private static ComputerReply read(ComputerBlockEntity computer, String path) {
        try {
            return reply(computer, ComputerReply.Kind.FILE, path,
                    Arrays.asList(computer.disk().read(path).split("\n", -1)), "");
        } catch (FsException e) {
            return reply(computer, ComputerReply.Kind.FILE, path, List.of(), e.getMessage());
        }
    }

    private static ComputerReply change(ServerPlayer player, ComputerBlockEntity computer, ComputerRequest request) {
        String path = VirtualFileSystem.normalize("/", request.argument());
        VirtualFileSystem disk = computer.disk();
        String error = "";
        try {
            if (!Shell.isAdmin(player, computer, true) && !Shell.userCanWrite(path)) {
                throw new FsException("Permission denied");
            }
            switch (request.op()) {
                case WRITE -> disk.write(path, request.data(), false);
                case MAKE_DIRECTORY -> disk.mkdir(path, false);
                case CREATE_FILE -> {
                    if (disk.exists(path)) {
                        throw new FsException("File exists");
                    }
                    disk.write(path, "", false);
                }
                default -> disk.remove(path, true);
            }
            computer.diskChanged();
        } catch (FsException e) {
            error = e.getMessage();
        }
        return request.op() == ComputerRequest.Op.WRITE
                ? reply(computer, ComputerReply.Kind.SAVED, path, List.of(), error)
                : listing(computer, VirtualFileSystem.parent(path), error);
    }

    /** A page of a computer of the network. The errors are keys that the client translates. */
    private static ComputerReply page(ServerPlayer player, ComputerBlockEntity computer, String url) {
        WebAddress address = WebAddress.parse(url);
        if (address == null) {
            return reply(computer, ComputerReply.Kind.PAGE, url, List.of(), "unknown_host");
        }
        Lan lan = Lan.from((ServerLevel) player.level(), computer);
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
            } else if ((target = host.get().computer()) == null && !host.get().isGateway()) {
                error = "refused";
            }
        }
        boolean portal = lan.online() && (address.host().equals(Lan.GATEWAY_NAME) || address.host().equals(Lan.GATEWAY_IP));
        List<String> lines = List.of();
        if (portal) {
            error = address.path().equals("/") ? "" : "not_found";
            lines = error.isEmpty() ? Portal.links(lan) : lines;
            lan.find(Lan.GATEWAY_NAME).ifPresent(host -> lan.traffic(computer, host));
        }
        if (target != null) {
            ComputerBlockEntity shown = target;
            lan.hosts().stream().filter(host -> host.computer() == shown).findFirst()
                    .ifPresent(host -> lan.traffic(computer, host));
            if (!Shell.hasWeb(target)) {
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

    private static ComputerReply complete(ServerPlayer player, ComputerBlockEntity computer, String text) {
        Session session = state(player, computer.getBlockPos()).session;
        Completion.Result result = Completion.complete(session, Lan.from((ServerLevel) player.level(), computer), computer, text);
        List<String> lines = new ArrayList<>();
        lines.add(text);
        lines.addAll(result.choices());
        return reply(computer, ComputerReply.Kind.COMPLETION, result.text(), lines, "");
    }

    /** Renames, moves or copies a file, never over an existing one. */
    private static ComputerReply transfer(ServerPlayer player, ComputerBlockEntity computer, ComputerRequest request) {
        String from = VirtualFileSystem.normalize("/", request.argument());
        String to = VirtualFileSystem.normalize("/", request.data());
        boolean move = request.op() == ComputerRequest.Op.MOVE;
        VirtualFileSystem disk = computer.disk();
        boolean admin = Shell.isAdmin(player, computer, true);
        String error = "";
        try {
            if (!admin && !(Shell.userCanWrite(to) && (!move || Shell.userCanWrite(from)))) {
                throw new FsException("Permission denied");
            }
            if (!move && from.equals(to)) {
                String copy = to + "-copy";
                for (int i = 2; disk.exists(copy); i++) {
                    copy = to + "-copy" + i;
                }
                to = copy;
            }
            if (disk.exists(to)) {
                throw new FsException("File exists");
            }
            if (move) {
                disk.move(from, to);
            } else {
                disk.copy(from, to);
            }
            computer.diskChanged();
        } catch (FsException e) {
            error = e.getMessage();
        }
        return listing(computer, VirtualFileSystem.parent(to), error);
    }

    private static List<String> savedBookmarks(ComputerBlockEntity computer) {
        try {
            return computer.disk().read(BOOKMARKS_FILE).lines()
                    .filter(line -> WebAddress.parse(line) != null).limit(MAX_BOOKMARKS).toList();
        } catch (FsException e) {
            return List.of();
        }
    }

    private static ComputerReply bookmarks(ComputerBlockEntity computer, String error) {
        return reply(computer, ComputerReply.Kind.BOOKMARKS, "", savedBookmarks(computer), error);
    }

    private static ComputerReply bookmark(ComputerBlockEntity computer, String url) {
        WebAddress address = WebAddress.parse(url);
        String error = "";
        if (address != null) {
            List<String> saved = new ArrayList<>(savedBookmarks(computer));
            if (!saved.remove(address.toString())) {
                if (saved.size() >= MAX_BOOKMARKS) {
                    return bookmarks(computer, "No space left on device");
                }
                saved.add(address.toString());
            }
            try {
                computer.disk().mkdir(VirtualFileSystem.HOME, true);
                computer.disk().write(BOOKMARKS_FILE, saved.stream().map(line -> line + "\n").collect(Collectors.joining()), false);
                computer.diskChanged();
            } catch (FsException e) {
                error = e.getMessage();
            }
        }
        return bookmarks(computer, error);
    }

    private static ComputerReply chat(ComputerBlockEntity computer, String error) {
        return reply(computer, ComputerReply.Kind.CHAT, Chat.accepts(computer) ? "y" : "n", Chat.history(computer), error);
    }

    private static ComputerReply mesg(ServerPlayer player, ComputerBlockEntity computer, String value) {
        if (!value.equals("y") && !value.equals("n")) {
            return chat(computer, "Invalid argument");
        }
        if (!Shell.isAdmin(player, computer, true)) {
            return chat(computer, "Permission denied");
        }
        try {
            computer.disk().mkdir(VirtualFileSystem.parent(Chat.SETTING_FILE), true);
            computer.disk().write(Chat.SETTING_FILE, value + "\n", false);
            computer.diskChanged();
        } catch (FsException e) {
            return chat(computer, e.getMessage());
        }
        return chat(computer, "");
    }

    private static ComputerReply network(ServerPlayer player, ComputerBlockEntity computer) {
        Lan lan = Lan.from((ServerLevel) player.level(), computer);
        List<String> lines = lan.hosts().stream()
                .sorted(java.util.Comparator.comparingInt(Lan.Host::address))
                .map(host -> {
                    ComputerBlockEntity machine = host.computer();
                    String flags = "";
                    if (machine != null) {
                        flags += machine == computer ? "self," : "";
                        flags += Shell.hasWeb(machine) ? "web," : "";
                        flags += machine != computer && machine.allowsSsh(player) ? "ssh," : "";
                    }
                    return host.ip() + "\t" + host.name() + "\t" + (host.isGateway() ? "server" : "computer")
                            + "\t" + (host.up() ? "up" : "down") + "\t" + flags;
                })
                .toList();
        return reply(computer, ComputerReply.Kind.NETWORK, "", lines, lan.online() ? "" : "no_network");
    }
}
