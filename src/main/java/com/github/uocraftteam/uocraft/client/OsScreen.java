package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.ComputerServer;
import com.github.uocraftteam.uocraft.computer.ComputerState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/** The operating system of a computer: a desktop with windows. It only shows what the server says. */
public final class OsScreen extends Screen {
    private static final int TASKBAR = 14;
    private static final int ICON_WIDTH = 58;
    private static final int ICON_HEIGHT = 28;
    private static final int MAX_CHAT = 100;
    private static final long TOAST_MILLIS = 5000;

    private record Program(Icon icon, String name, Class<? extends OsWindow> type) {
    }

    private static final List<Program> PROGRAMS = List.of(
            new Program(Icon.TERMINAL, "terminal", TerminalWindow.class),
            new Program(Icon.FILES, "files", FilesWindow.class),
            new Program(Icon.EDITOR, "editor", EditorWindow.class),
            new Program(Icon.BROWSER, "browser", BrowserWindow.class),
            new Program(Icon.MESSAGES, "messages", MessagesWindow.class),
            new Program(Icon.PROCESSES, "processes", ProcessesWindow.class),
            new Program(Icon.NETWORK, "network", NetworkWindow.class),
            new Program(Icon.SERVER, "server", ServerWindow.class));

    private final BlockPos pos;
    /** Back to front: the last one is the focused one. */
    private final List<OsWindow> windows = new ArrayList<>();
    /** In the order they were opened, for the task bar. */
    private final List<OsWindow> tasks = new ArrayList<>();
    private ComputerState state;
    /** Terminals closed here that the server may still list for a moment. */
    private final Set<Integer> closing = new HashSet<>();
    /** The live messages since the computer was opened. */
    private final List<String> chat = new ArrayList<>();
    /** What kind of message arrived while nobody was looking, or an empty string. */
    private String unread = "";
    private String toast = "";
    private long toastUntil;
    private String host;
    private String address;
    private @Nullable OsWindow dragged;
    private double grabX;
    private double grabY;

    OsScreen(ComputerReply opening) {
        super(Component.translatable("gui.uocraft.os.title"));
        this.pos = opening.pos();
        this.state = new ComputerState(pos, opening.host(), opening.ip(), List.of(), List.of(), List.of());
        this.host = opening.host();
        this.address = opening.ip();
    }

    @Override
    public Font getFont() {
        return font;
    }

    BlockPos pos() {
        return pos;
    }

    ComputerState state() {
        return state;
    }

    List<String> chat() {
        return chat;
    }

    void chat(String line) {
        chat.add(line);
        if (chat.size() > MAX_CHAT) {
            chat.removeFirst();
        }
    }

    /** Shows a short message over everything for a few seconds. */
    void toast(String text) {
        toast = text;
        toastUntil = Util.getMillis() + TOAST_MILLIS;
    }

    void send(ComputerRequest.Op op, String argument, String data) {
        ClientPacketDistributor.sendToServer(new ComputerRequest(pos, op, argument, data));
    }

    void receive(ComputerReply reply) {
        if (!reply.pos().equals(pos)) {
            return;
        }
        host = reply.host();
        address = reply.ip();
        if (reply.kind() == ComputerReply.Kind.NOTICE) {
            notice(reply.title(), reply.lines().get(0), reply.lines().get(1));
        } else if (reply.kind() == ComputerReply.Kind.FAILED) {
            toast(reply.error());
        }
        List.copyOf(windows).forEach(window -> window.receive(reply));
    }

    private void notice(String kind, String from, String text) {
        boolean mail = kind.equals("mail");
        if (!mail) {
            chat(from + (kind.equals("wall") ? " > " + OsWindow.translate("messages.everyone") : "") + ": " + text);
        }
        if (!(focused() instanceof MessagesWindow window && window.showsMail() == mail)) {
            unread = kind;
            toast(mail ? OsWindow.translate("messages.new_mail", from) : from + ": " + text);
        }
    }

    /** Opens a window for each terminal of the player, and closes the ones of those that ended. */
    void receive(ComputerState update) {
        if (!update.pos().equals(pos)) {
            return;
        }
        state = update;
        host = update.host();
        address = update.ip();
        Set<Integer> alive = new HashSet<>();
        update.terminals().forEach(terminal -> alive.add(terminal.id()));
        closing.retainAll(alive);
        for (OsWindow window : List.copyOf(windows)) {
            if (window instanceof TerminalWindow terminal && !alive.remove(terminal.id)) {
                windows.remove(window);
                tasks.remove(window);
            }
        }
        alive.stream().filter(id -> !closing.contains(id)).sorted().forEach(id -> add(new TerminalWindow(this, id)));
    }

    Area desktop() {
        return new Area(0, 0, width, height - TASKBAR);
    }

    /** Brings the window of a program to the front, opening it if needed. */
    private <T extends OsWindow> T show(Class<T> type, Supplier<T> factory) {
        for (OsWindow window : windows) {
            if (type.isInstance(window)) {
                focus(window);
                return type.cast(window);
            }
        }
        return add(factory.get());
    }

    private <T extends OsWindow> T add(T window) {
        Area desktop = desktop();
        // The icons stay in sight, however small the screen is
        int width = Math.min(window.bounds.width(), desktop.width() - ICON_WIDTH - 8);
        int height = Math.min(window.bounds.height(), desktop.height() - 4);
        int step = windows.size() * 14;
        window.bounds = new Area(Math.max(0, Math.min(ICON_WIDTH + 6 + step, desktop.width() - width)),
                Math.max(0, Math.min(4 + step, desktop.height() - height)), width, height);
        windows.add(window);
        tasks.add(window);
        return window;
    }

    private void launch(Class<? extends OsWindow> type) {
        if (type == TerminalWindow.class) {
            terminal("");
        } else if (type == FilesWindow.class) {
            show(FilesWindow.class, () -> new FilesWindow(this));
        } else if (type == EditorWindow.class) {
            show(EditorWindow.class, () -> new EditorWindow(this));
        } else if (type == BrowserWindow.class) {
            show(BrowserWindow.class, () -> new BrowserWindow(this));
        } else if (type == MessagesWindow.class) {
            MessagesWindow messages = show(MessagesWindow.class, () -> new MessagesWindow(this));
            if (!unread.isEmpty()) {
                messages.showMail(unread.equals("mail"));
            }
        } else if (type == ProcessesWindow.class) {
            show(ProcessesWindow.class, () -> new ProcessesWindow(this));
        } else if (type == ServerWindow.class) {
            show(ServerWindow.class, () -> new ServerWindow(this));
        } else {
            show(NetworkWindow.class, () -> new NetworkWindow(this));
        }
    }

    void edit(String path) {
        show(EditorWindow.class, () -> new EditorWindow(this)).open(path);
    }

    void browse(String url) {
        show(BrowserWindow.class, () -> new BrowserWindow(this)).visit(url);
    }

    /** Opens another terminal and runs a command in it, if it is not empty. Its window appears when the server says so. */
    void terminal(String command) {
        send(ComputerRequest.Op.TERMINAL, "", command);
    }

    private void close(OsWindow window) {
        if (window.mayClose()) {
            windows.remove(window);
            tasks.remove(window);
            if (window instanceof TerminalWindow terminal) {
                closing.add(terminal.id);
            }
            window.closed();
        }
    }

    private void focus(OsWindow window) {
        windows.remove(window);
        windows.add(window);
    }

    private @Nullable OsWindow focused() {
        return windows.isEmpty() ? null : windows.getLast();
    }

    @Override
    protected void init() {
        minecraft.textInputManager().startTextInput(this);
        Area desktop = desktop();
        for (OsWindow window : windows) {
            // The window may have been resized: keep every window inside
            Area bounds = window.bounds;
            int width = Math.min(bounds.width(), desktop.width());
            int height = Math.min(bounds.height(), desktop.height());
            window.bounds = new Area(Math.clamp(bounds.x(), 0, desktop.width() - width),
                    Math.clamp(bounds.y(), 0, desktop.height() - height), width, height);
        }
    }

    @Override
    public void removed() {
        minecraft.textInputManager().stopTextInput(this);
        if (minecraft.getConnection() != null) {
            send(ComputerRequest.Op.CLOSE, "", "");
        }
    }

    @Override
    public void tick() {
        if (minecraft.player == null || minecraft.level == null
                || !minecraft.player.isWithinBlockInteractionRange(pos, ComputerServer.REACH_BUFFER)) {
            onClose();
            return;
        }
        BlockState state = minecraft.level.getBlockState(pos);
        if (!(state.getBlock() instanceof ComputerBlock) || !ComputerBlock.isComplete(state)) {
            onClose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false; // The server has to keep answering
    }

    @Override
    public boolean isInGameUi() {
        return true;
    }

    private Area icon(int index) {
        int size = Math.clamp((height - TASKBAR - 3) / PROGRAMS.size(), 20, ICON_HEIGHT);
        return new Area(3, 3 + index * size, ICON_WIDTH, size - 1);
    }

    private Area task(int index) {
        int room = width - 4 - font.width(status()) - 16;
        int size = Math.clamp(room / Math.max(1, tasks.size()), 18, 72);
        return new Area(2 + index * size, height - TASKBAR + 1, size - 2, Theme.BUTTON);
    }

    private String status() {
        return address.isEmpty() ? host + "  " + OsWindow.translate("offline") : host + "  " + address;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fillGradient(0, 0, width, height, Theme.DESKTOP_TOP, Theme.DESKTOP_BOTTOM);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        for (int i = 0; i < PROGRAMS.size(); i++) {
            Area area = icon(i);
            if (area.contains(mouseX, mouseY) && windows.stream().noneMatch(window -> window.frame().contains(mouseX, mouseY))) {
                graphics.fill(area.x(), area.y(), area.right(), area.bottom(), 0x30FFFFFF);
            }
            PROGRAMS.get(i).icon().draw(graphics, area.x() + (area.width() - Icon.WIDTH) / 2, area.y() + 2);
            String label = Theme.fit(font, OsWindow.translate(PROGRAMS.get(i).name()), area.width());
            Theme.text(graphics, font, label, area.x() + (area.width() - font.width(label)) / 2, area.y() + 16, Theme.TEXT);
            if (!unread.isEmpty() && PROGRAMS.get(i).type() == MessagesWindow.class) {
                graphics.fill(area.x() + 36, area.y() + 1, area.x() + 41, area.y() + 6, Theme.BAD);
            }
        }
        if (focused() instanceof MessagesWindow) {
            unread = "";
        }

        for (OsWindow window : windows) {
            graphics.nextStratum();
            window.draw(graphics, mouseX, mouseY, window == focused());
        }

        graphics.nextStratum();
        graphics.fill(0, height - TASKBAR, width, height, Theme.BAR);
        for (int i = 0; i < tasks.size(); i++) {
            OsWindow window = tasks.get(i);
            Area area = task(i);
            graphics.fill(area.x(), area.y(), area.right(), area.bottom(), window == focused() ? Theme.TITLE_FOCUSED : Theme.PANEL);
            window.icon.draw(graphics, area.x() + 2, area.y() + 1);
            if (area.width() > 30) {
                Theme.text(graphics, font, Theme.fit(font, window.title(), area.width() - 18), area.x() + 16, area.y() + 2, Theme.TEXT);
            }
        }
        String status = status();
        int x = width - 4 - font.width(status);
        Theme.text(graphics, font, status, x, height - TASKBAR + 3, address.isEmpty() ? Theme.MUTED : Theme.TEXT);
        graphics.fill(x - 9, height - TASKBAR + 4, x - 4, height - TASKBAR + 9, address.isEmpty() ? Theme.BAD : Theme.GOOD);

        if (Util.getMillis() < toastUntil) {
            String text = Theme.fit(font, toast, width - 20);
            int left = width - font.width(text) - 14;
            graphics.fill(left, height - TASKBAR - 18, width - 4, height - TASKBAR - 4, Theme.BAR);
            graphics.outline(left, height - TASKBAR - 18, width - 4 - left, 14, Theme.BORDER_FOCUSED);
            Theme.text(graphics, font, text, left + 5, height - TASKBAR - 15, Theme.TEXT);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse()) {
            return true;
        }
        double x = event.x();
        double y = event.y();
        if (y >= height - TASKBAR) {
            for (int i = 0; i < tasks.size(); i++) {
                if (task(i).contains(x, y)) {
                    focus(tasks.get(i));
                }
            }
            return true;
        }
        for (int i = windows.size() - 1; i >= 0; i--) {
            OsWindow window = windows.get(i);
            if (!window.frame().contains(x, y)) {
                continue;
            }
            focus(window);
            if (window.closeButton().contains(x, y)) {
                close(window);
            } else if (window.maximizeButton().contains(x, y)
                    || doubleClick && y < window.frame().y() + OsWindow.TITLE_BAR) {
                window.maximized = !window.maximized;
            } else if (y < window.frame().y() + OsWindow.TITLE_BAR) {
                if (!window.maximized) {
                    dragged = window;
                    grabX = x - window.bounds.x();
                    grabY = y - window.bounds.y();
                }
            } else if (window.content().contains(x, y)) {
                window.click(window.content(), x, y, doubleClick);
            }
            return true;
        }
        for (int i = 0; i < PROGRAMS.size(); i++) {
            if (icon(i).contains(x, y)) {
                launch(PROGRAMS.get(i).type());
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragged == null) {
            return false;
        }
        Area bounds = dragged.bounds;
        // Part of the title bar always stays on the desktop, so that the window can be brought back
        int x = Math.clamp((int) (event.x() - grabX), 30 - bounds.width(), width - 30);
        int y = Math.clamp((int) (event.y() - grabY), 0, height - TASKBAR - OsWindow.TITLE_BAR);
        dragged.bounds = new Area(x, y, bounds.width(), bounds.height());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragged = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        for (int i = windows.size() - 1; i >= 0; i--) {
            if (windows.get(i).frame().contains(x, y)) {
                windows.get(i).scroll(scrollY > 0 ? -3 : 3);
                break;
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            onClose();
        } else if (focused() != null) {
            focused().key(event);
        }
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        OsWindow focused = focused();
        if (focused != null) {
            focused.type(event.codepointAsString());
        }
        return true;
    }
}
