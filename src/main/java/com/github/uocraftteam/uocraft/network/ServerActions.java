package com.github.uocraftteam.uocraft.network;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.os.ShellError;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.github.uocraftteam.uocraft.os.kernel.Kernel;
import com.github.uocraftteam.uocraft.os.kernel.Proc;
import com.github.uocraftteam.uocraft.os.kernel.Terminal;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

/** Does what players ask, after checking that they may. The client is never trusted. */
public final class ServerActions {
    private ServerActions() {
    }

    static void handle(ComputerActionPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            ComputerReplyPayload reply = apply(payload, player);
            if (reply != null) {
                context.reply(reply);
            }
        }
    }

    /** @return what to answer, or null */
    public static @Nullable ComputerReplyPayload apply(ComputerActionPayload payload, ServerPlayer player) {
        if (!player.level().isLoaded(payload.pos())
                || !(player.level().getBlockEntity(payload.pos()) instanceof ComputerBlockEntity computer)) {
            return null;
        }
        if (payload.action() == ComputerActionPayload.Action.CLOSE) {
            computer.stopWatching(player);
            return null;
        }
        if (!computer.canUse(player) || !computer.acceptAction()) {
            return null;
        }
        computer.boot();
        try {
            return perform(payload, computer.kernel());
        } catch (ShellError e) {
            return reply(payload, ComputerReplyPayload.Kind.ERROR, payload.text(), e.getMessage());
        }
    }

    private static ComputerReplyPayload reply(ComputerActionPayload payload, ComputerReplyPayload.Kind kind,
                                              String path, String content) {
        return new ComputerReplyPayload(payload.pos(), kind, path, content);
    }

    private static @Nullable ComputerReplyPayload perform(ComputerActionPayload payload, Kernel kernel) {
        FileSystem files = kernel.files();
        int number = payload.number();
        switch (payload.action()) {
            case NEW_TERMINAL -> kernel.openTerminal();
            case CLOSE_TERMINAL -> kernel.closeTerminal(number);
            case INPUT -> kernel.type(number, payload.text().replace("\n", " ").replace("\r", ""));
            case INTERRUPT -> kernel.interrupt(number);
            case END_INPUT -> kernel.endInput(number);
            case LIST -> {
                String path = FileSystem.resolve(FileSystem.HOME, payload.text());
                StringBuilder listing = new StringBuilder();
                String prefix = path.equals("/") ? "/" : path + "/";
                for (String name : files.list(path)) {
                    listing.append(files.isDirectory(prefix + name) ? "d " : "f ").append(name).append('\n');
                }
                return reply(payload, ComputerReplyPayload.Kind.LISTING, path, listing.toString());
            }
            case READ -> {
                String path = FileSystem.resolve(FileSystem.HOME, payload.text());
                return reply(payload, ComputerReplyPayload.Kind.FILE, path, files.read(path));
            }
            case WRITE -> {
                String path = FileSystem.resolve(FileSystem.HOME, payload.text());
                files.write(path, payload.content().replace("\r", ""));
                return reply(payload, ComputerReplyPayload.Kind.SAVED, path, "");
            }
            case CREATE_FILE, MAKE_DIRECTORY -> {
                String path = FileSystem.resolve(FileSystem.HOME, payload.text());
                if (payload.action() == ComputerActionPayload.Action.MAKE_DIRECTORY) {
                    files.mkdir(path);
                } else if (files.exists(path)) {
                    throw new ShellError("File exists");
                } else {
                    files.write(path, "");
                }
                return reply(payload, ComputerReplyPayload.Kind.SAVED, path, "");
            }
            case DELETE -> {
                String path = FileSystem.resolve(FileSystem.HOME, payload.text());
                files.remove(path);
                return reply(payload, ComputerReplyPayload.Kind.SAVED, path, "");
            }
            case RUN -> {
                String path = FileSystem.resolve(FileSystem.HOME, payload.text());
                files.read(path);
                if (!path.matches("[A-Za-z0-9._+/-]+")) {
                    throw new ShellError("Invalid file name");
                }
                Terminal terminal = kernel.openTerminal();
                kernel.type(terminal.id(), "sh " + path);
                return reply(payload, ComputerReplyPayload.Kind.STARTED, path, Integer.toString(terminal.id()));
            }
            case KILL -> {
                Proc process = kernel.process(number);
                if (process != null) {
                    kernel.kill(process, 137);
                }
            }
            default -> {
            }
        }
        return null;
    }
}
