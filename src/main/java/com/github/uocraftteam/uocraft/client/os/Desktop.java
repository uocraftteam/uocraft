package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.network.ComputerActionPayload;
import com.github.uocraftteam.uocraft.network.ComputerReplyPayload;
import com.github.uocraftteam.uocraft.network.ComputerStatePayload;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The windows of one computer on this client. It outlives the screen, so that what was being written in the
 * editor is still there after closing it. What the computer really holds is in the server.
 */
public final class Desktop {
    private static final Map<BlockPos, Desktop> OPENED = new HashMap<>();

    private final BlockPos pos;
    private ComputerStatePayload state;
    /** From the back to the front: the last one has the focus. */
    final List<Window> windows = new ArrayList<>();
    private int width = 320;
    private int height = 200;
    private int opened;
    /** Whether a terminal has been asked for, so that the screen starts with one. */
    private boolean askedForTerminal;
    /** Terminals whose window was closed and that the server has not removed yet. */
    private final java.util.Set<Integer> closing = new java.util.HashSet<>();
    private @Nullable String notice;
    private int noticeTicks;
    private boolean good;

    private Desktop(ComputerStatePayload state) {
        this.pos = state.pos();
        this.state = state;
    }

    /** The desktop of a computer, as it was left if it was opened before. */
    public static Desktop of(ComputerStatePayload state) {
        Desktop desktop = OPENED.get(state.pos());
        // A different computer in the same place starts clean
        if (desktop == null || !desktop.state.hostname().equals(state.hostname())) {
            desktop = new Desktop(state);
            OPENED.put(state.pos(), desktop);
        }
        desktop.askedForTerminal = false;
        return desktop;
    }

    public static void forgetAll() {
        OPENED.clear();
    }

    public BlockPos pos() {
        return pos;
    }

    ComputerStatePayload state() {
        return state;
    }

    void send(ComputerActionPayload.Action action, int number, String text, String content) {
        ClientPacketDistributor.sendToServer(new ComputerActionPayload(pos, action, number, text, content));
    }

    void send(ComputerActionPayload.Action action) {
        send(action, 0, "", "");
    }

    void send(ComputerActionPayload.Action action, String text) {
        send(action, 0, text, "");
    }

    public void update(ComputerStatePayload update) {
        state = update.merge(state);
        // A window for each terminal, and none for those that are gone
        windows.removeIf(window -> window instanceof TerminalWindow terminal
                && update.terminals().stream().noneMatch(term -> term.id() == terminal.id));
        closing.removeIf(id -> update.terminals().stream().noneMatch(term -> term.id() == id));
        for (ComputerStatePayload.Term term : update.terminals()) {
            if (!closing.contains(term.id()) && windows.stream().noneMatch(window -> window instanceof TerminalWindow terminal && terminal.id == term.id())) {
                add(new TerminalWindow(this, term.id()));
            }
        }
        // Only when the computer is opened: a terminal the player closes stays closed
        if (!askedForTerminal) {
            askedForTerminal = true;
            if (update.terminals().isEmpty() && windows.isEmpty()) {
                send(ComputerActionPayload.Action.NEW_TERMINAL);
            }
        }
    }

    public void reply(ComputerReplyPayload reply) {
        if (reply.kind() == ComputerReplyPayload.Kind.ERROR) {
            good = false;
            notice = reply.path().isEmpty() ? reply.content() : reply.path() + ": " + reply.content();
            noticeTicks = 100;
        }
        List.copyOf(windows).forEach(window -> window.reply(reply));
    }

    boolean unsaved() {
        return windows.stream().anyMatch(Window::unsaved);
    }

    /** A notice that is good news. */
    void tell(String message) {
        notice = message;
        noticeTicks = 100;
        good = true;
    }

    boolean goodNews() {
        return good;
    }

    void warn(String message) {
        good = false;
        notice = message;
        noticeTicks = 80;
    }

    @Nullable String notice() {
        return noticeTicks > 0 ? notice : null;
    }

    void tick() {
        noticeTicks--;
        windows.forEach(Window::tick);
    }

    void resize(int newWidth, int newHeight) {
        width = newWidth;
        height = newHeight;
        windows.forEach(this::clamp);
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    /** Keeps a window inside the desktop, with its title bar reachable. */
    void clamp(Window window) {
        if (window.maximized) {
            window.x = Screens.MARGIN;
            window.y = Screens.MARGIN;
            window.width = width;
            window.height = height;
            return;
        }
        window.width = Math.min(Math.max(window.width, window.app.minWidth), width);
        window.height = Math.min(Math.max(window.height, window.app.minHeight), height);
        window.x = Math.clamp(window.x, Screens.MARGIN, Screens.MARGIN + width - window.width);
        window.y = Math.clamp(window.y, Screens.MARGIN, Screens.MARGIN + height - window.height);
    }

    void add(Window window) {
        // In a cascade, so that no window hides another completely
        int step = opened++ % 5;
        window.x = Screens.MARGIN + Screens.ICON_COLUMN + 2 + step * 14;
        window.y = Screens.MARGIN + 6 + step * 14;
        clamp(window);
        windows.add(window);
    }

    void focus(Window window) {
        window.minimized = false;
        if (windows.remove(window)) {
            windows.add(window);
        }
    }

    void minimize(Window window) {
        window.minimized = true;
        if (windows.remove(window)) {
            windows.addFirst(window);
        }
    }

    /** The window that gets the keyboard, or null. */
    @Nullable Window focused() {
        return windows.isEmpty() || windows.getLast().minimized ? null : windows.getLast();
    }

    void close(Window window) {
        if (!window.mayClose()) {
            return;
        }
        if (window instanceof TerminalWindow terminal) {
            closing.add(terminal.id);
        }
        windows.remove(window);
        window.closed();
    }

    /** Starts a program, or brings it to the front if it only has one window. */
    void launch(App app) {
        if (app == App.TERMINAL) {
            if (state.terminals().size() >= com.github.uocraftteam.uocraft.os.Limits.MAX_TERMINALS) {
                good = false;
                notice = Draw.text("too_many");
                noticeTicks = 60;
            } else {
                closing.clear(); // The new one may take the number of a closed one
                send(ComputerActionPayload.Action.NEW_TERMINAL);
            }
            return;
        }
        if (app != App.EDITOR) {
            for (Window window : windows) {
                if (window.app == app) {
                    focus(window);
                    return;
                }
            }
        }
        add(switch (app) {
            case EDITOR -> new EditorWindow(this, null);
            case FILES -> new FilesWindow(this);
            case PACKAGES -> new PackagesWindow(this);
            default -> new MonitorWindow(this);
        });
    }

    /** Opens a file in the editor, in the window that already has it if there is one. */
    void edit(String path) {
        for (Window window : windows) {
            if (window instanceof EditorWindow editor && editor.path().equals(path)) {
                focus(window);
                return;
            }
        }
        add(new EditorWindow(this, path));
    }
}
