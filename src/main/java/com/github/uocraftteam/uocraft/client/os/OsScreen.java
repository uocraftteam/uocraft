package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.os.OsLimits;
import com.github.uocraftteam.uocraft.os.OsReplyPayload;
import com.github.uocraftteam.uocraft.os.OsRequestPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.ArrayList;
import java.util.List;

/** The desktop of a computer. It only shows what the server says and asks it for things. */
public final class OsScreen extends Screen {
    private static final int TASKBAR = 16;
    private static final int ICON_WIDTH = 56;
    private static final int ICON_HEIGHT = 36;

    private enum State { BOOTING, ONLINE, OFFLINE }

    private final BlockPos computer;
    private State state = State.BOOTING;
    String user = "";
    String host = "";
    String home = "/";
    String cwd = "/";

    private final TerminalWindow terminal = new TerminalWindow(this);
    private final FilesWindow files = new FilesWindow(this);
    private final EditorWindow editor = new EditorWindow(this);
    private final MessagesWindow messages = new MessagesWindow(this);
    private final StatusWindow status = new StatusWindow(this);
    private final TasksWindow tasks = new TasksWindow(this);
    private final List<OsWindow> apps = List.of(terminal, files, editor, messages, tasks, status);
    /** Open windows, the last one on top. */
    private final List<OsWindow> stack = new ArrayList<>();

    /** The window the mouse holds since its last click: moving it, resizing it or inside it. */
    private OsWindow held;
    private boolean moving;
    /** Sides being dragged, see {@link OsWindow#edges}. */
    private int resizing;
    private int dragX;
    private int dragY;
    private int ticks;
    private boolean greeted;
    private boolean escapeWarned;
    /** "user@host" of what the windows show, to keep it when logging into the same again. */
    private String account = "";
    /** Full text of something cut, under the mouse in this frame. */
    String tooltip = "";
    private String toast = "";
    private int toastTicks;

    public OsScreen(BlockPos computer) {
        super(Component.translatable("os.uocraft.title"));
        this.computer = computer;
    }

    BlockPos computer() {
        return computer;
    }

    /** Whether the answer to the last change asked for belongs to the tasks window. */
    private boolean tasksAsked;

    void send(int op, String target, String data, long number) {
        switch (op) {
            case OsRequestPayload.TASK_ADD, OsRequestPayload.TASK_REMOVE,
                 OsRequestPayload.TASK_SUBMIT, OsRequestPayload.TASK_GRADE -> tasksAsked = true;
            case OsRequestPayload.MKDIR, OsRequestPayload.TOUCH, OsRequestPayload.DELETE, OsRequestPayload.MOVE,
                 OsRequestPayload.COPY, OsRequestPayload.SAY, OsRequestPayload.MAIL_SEND -> tasksAsked = false;
            default -> {
            }
        }
        ClientPacketDistributor.sendToServer(new OsRequestPayload(computer, op, target, data, number));
    }

    String shortPath(String path) {
        return path.equals(home) ? "~" : path.startsWith(home + "/") ? "~" + path.substring(home.length()) : path;
    }

    void edit(String path) {
        launch(editor);
        editor.open(path);
    }

    /** The player turns the computer on again: the windows are as they were left. */
    void reopen() {
        state = State.BOOTING;
        greeted = false;
        escapeWarned = false;
        held = null;
        toastTicks = 0;
    }

    private void hello() {
        // Nowhere in particular the first time: the server picks the home directory
        send(OsRequestPayload.HELLO, "", account.isEmpty() || cwd.length() > OsLimits.MAX_PATH ? "" : cwd, 0);
    }

    @Override
    protected void init() {
        // Without this the keyboard sends keys but no characters
        minecraft.onTextInputFocusChange(this, true);
        apps.forEach(this::clamp);
        if (!greeted) {
            greeted = true;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, 1.2F, 0.25F));
            hello();
        }
    }

    @Override
    public void removed() {
        minecraft.onTextInputFocusChange(this, false);
        if (minecraft.getConnection() != null) {
            send(OsRequestPayload.CLOSE, "", "", 0);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        ticks++;
        if (toastTicks > 0) {
            toastTicks--;
        }
        if (state == State.OFFLINE && ticks % 40 == 0) {
            hello();
        } else if (state == State.ONLINE && status.open && !status.minimized && ticks % 40 == 0) {
            send(OsRequestPayload.STATUS, "", "", 0);
        }
    }

    // ---- what the server says ----

    void receive(OsReplyPayload reply) {
        switch (reply.kind()) {
            case OsReplyPayload.HELLO -> welcome(reply);
            case OsReplyPayload.OFFLINE -> {
                state = State.OFFLINE;
                host = "";
            }
            case OsReplyPayload.TERM -> {
                if (reply.number() == 1) {
                    terminal.clear();
                }
                terminal.print(reply.data(), Draw.INK);
                cwd = reply.target();
            }
            case OsReplyPayload.LIST -> files.listed(reply.target(), reply.data());
            case OsReplyPayload.LIST_ERROR -> files.failed(reply.target(), reply.data());
            case OsReplyPayload.FILE ->
                    editor.received(reply.target(), reply.data(), reply.number() >> 1, (reply.number() & 1) != 0);
            case OsReplyPayload.FILE_ERROR -> editor.failed(reply.target(), reply.data());
            case OsReplyPayload.STAT -> editor.stat(reply.target(), reply.number());
            case OsReplyPayload.SAVED -> editor.saved(reply.target(), reply.number());
            case OsReplyPayload.CONFLICT -> editor.conflict(reply.target(), reply.number());
            case OsReplyPayload.MAIL -> messages.mailbox(reply.data());
            case OsReplyPayload.NOTICE -> notice(reply);
            case OsReplyPayload.STATUS -> status.received(reply.data());
            case OsReplyPayload.RESULT -> {
                if (tasksAsked) {
                    tasks.result(reply.data());
                } else {
                    files.result(reply.data());
                    messages.result(reply.data());
                }
            }
            case OsReplyPayload.COMPLETE -> terminal.completed(reply.target(), reply.data());
            case OsReplyPayload.TASKS -> tasks.listed(reply.data());
            case OsReplyPayload.TASK -> tasks.detail(reply.number(), reply.data());
            case OsReplyPayload.CHANGED -> stack.forEach(OsWindow::changed);
            default -> {
            }
        }
    }

    private void welcome(OsReplyPayload reply) {
        String[] fields = reply.target().split("\n", 4);
        if (fields.length < 4) {
            return;
        }
        user = fields[0];
        host = fields[1];
        home = fields[2];
        cwd = fields[3];
        state = State.ONLINE;
        if (account.equals(user + "@" + host)) {
            stack.forEach(OsWindow::changed);
        } else {
            account = user + "@" + host;
            apps.forEach(OsWindow::reset);
            terminal.print(reply.data(), Draw.DIM);
        }
        if (stack.isEmpty()) {
            launch(terminal);
        }
    }

    private void notice(OsReplyPayload reply) {
        String from = reply.target();
        if (reply.number() == OsReplyPayload.NEW_MAIL) {
            toast(Component.translatable("os.uocraft.new_mail", from).getString());
            terminal.print("You have new mail from " + from + ".", Draw.WARNING);
        } else {
            boolean wall = reply.number() == OsReplyPayload.FROM_WALL;
            terminal.print((wall ? "Broadcast message from " : "Message from ") + from + "@" + host + ":", Draw.WARNING);
            terminal.print("  " + reply.data(), Draw.WARNING);
            messages.received(from + (wall ? " (wall)" : "") + ": " + reply.data());
            if (!from.equals(user)) {
                toast(from + ": " + reply.data());
            }
        }
        if (top() != messages) {
            messages.unread = true;
        }
    }

    private void toast(String text) {
        toast = text;
        toastTicks = 80;
    }

    // ---- windows ----

    private OsWindow top() {
        for (int i = stack.size() - 1; i >= 0; i--) {
            if (!stack.get(i).minimized) {
                return stack.get(i);
            }
        }
        return null;
    }

    private void raise(OsWindow window) {
        stack.remove(window);
        stack.add(window);
        window.minimized = false;
        if (window == messages) {
            messages.unread = false;
        }
    }

    private void launch(OsWindow window) {
        boolean opening = !window.open;
        window.open = true;
        clamp(window);
        raise(window);
        if (opening) {
            window.opened();
        }
    }

    void closeWindow(OsWindow window) {
        window.open = false;
        stack.remove(window);
    }

    private void clamp(OsWindow window) {
        if (width > 0) {
            window.clamp(width, height - TASKBAR);
        }
    }

    // ---- drawing ----

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        if (state != State.ONLINE) {
            g.fill(0, 0, width, height, 0xFF05070A);
            return;
        }
        g.fillGradient(0, 0, width, height, 0xFF14404A, 0xFF0B1B26);
        for (int x = 8; x < width; x += 16) {
            for (int y = 8; y < height; y += 16) {
                g.fill(x, y, x + 1, y + 1, 0x18FFFFFF);
            }
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        if (state != State.ONLINE) {
            boot(g);
            return;
        }
        tooltip = "";
        for (int i = 0; i < apps.size(); i++) {
            icon(g, i, mouseX, mouseY);
        }
        OsWindow focused = top();
        // Only the window under the mouse reacts to it
        OsWindow hovered = held != null ? held : at(mouseX, mouseY);
        if (hovered != null) {
            tooltip = ""; // An icon under a window
        }
        for (OsWindow window : stack) {
            if (!window.minimized) {
                g.nextStratum();
                boolean under = window == hovered;
                window.render(g, font, under ? mouseX : -1000, under ? mouseY : -1000, window == focused,
                        window == held ? resizing : 0);
            }
        }
        g.nextStratum();
        taskbar(g, mouseX, mouseY);
        if (toastTicks > 0) {
            int w = Math.min(width - 8, font.width(toast) + 12);
            Draw.box(g, width - w - 4, height - TASKBAR - 20, w, 16, Draw.RAISED, Draw.WARNING);
            Draw.fit(g, font, toast, width - w + 2, height - TASKBAR - 16, w - 12, Draw.INK);
        }
        if (!tooltip.isEmpty()) {
            g.nextStratum();
            List<FormattedCharSequence> lines = font.split(Component.literal(tooltip), Math.min(220, width - 16));
            int w = lines.stream().mapToInt(font::width).max().orElse(0) + 8;
            int h = lines.size() * 10 + 5;
            int x = Math.max(0, Math.min(mouseX + 8, width - w));
            int y = Math.max(0, mouseY - h - 2);
            Draw.box(g, x, y, w, h, Draw.DEEP, Draw.WARNING);
            for (int i = 0; i < lines.size(); i++) {
                g.text(font, lines.get(i), x + 4, y + 4 + i * 10, Draw.INK, false);
            }
        }
    }

    /** The top window under a point, counting the grips around it. */
    private OsWindow at(double x, double y) {
        for (int i = stack.size() - 1; i >= 0; i--) {
            OsWindow window = stack.get(i);
            if (!window.minimized && (window.contains(x, y) || window.edges(x, y) != 0)) {
                return window;
            }
        }
        return null;
    }

    private void boot(GuiGraphicsExtractor g) {
        List<String> lines = new ArrayList<>();
        lines.add("BIOS 1.0 - keyboard, mouse, monitor: OK");
        if (state == State.OFFLINE) {
            lines.add("Looking for a server...");
            lines.add("eth0: no carrier");
            lines.add("PANIC: root file system not found");
        }
        int y = 16;
        for (String line : lines) {
            Draw.text(g, font, line, 16, y, line.startsWith("PANIC") ? Draw.ERROR : Draw.DIM);
            y += 11;
        }
        if (state == State.OFFLINE) {
            y += 8;
            for (var part : font.split(Component.translatable("os.uocraft.offline"), width - 32)) {
                g.text(font, part, 16, y, Draw.WARNING, false);
                y += 11;
            }
            String dots = ".".repeat(ticks / 10 % 4);
            Draw.text(g, font, Component.translatable("os.uocraft.retrying").getString() + dots, 16, y + 8, Draw.INK);
        }
    }

    private void icon(GuiGraphicsExtractor g, int index, int mouseX, int mouseY) {
        int x = 2;
        int y = 4 + index * ICON_HEIGHT;
        if (OsWindow.inside(mouseX, mouseY, x, y, ICON_WIDTH, ICON_HEIGHT - 2)) {
            g.fill(x, y, x + ICON_WIDTH, y + ICON_HEIGHT - 2, 0x30FFFFFF);
        }
        int ix = x + ICON_WIDTH / 2 - 10;
        int iy = y + 2;
        switch (index) {
            case 0 -> {
                Draw.box(g, ix, iy, 20, 18, Draw.DEEP, Draw.INK);
                Draw.text(g, font, ">_", ix + 4, iy + 5, Draw.ACCENT);
            }
            case 1 -> {
                g.fill(ix, iy + 2, ix + 8, iy + 6, 0xFFD9A534);
                g.fill(ix, iy + 5, ix + 20, iy + 18, Draw.WARNING);
            }
            case 2 -> {
                g.fill(ix + 3, iy, ix + 17, iy + 18, Draw.INK);
                for (int line = 4; line < 16; line += 3) {
                    g.fill(ix + 6, iy + line, ix + 14, iy + line + 1, Draw.LINE);
                }
                g.fill(ix + 14, iy + 9, ix + 18, iy + 18, Draw.ACCENT);
            }
            case 3 -> {
                Draw.box(g, ix, iy + 3, 20, 14, Draw.INK, Draw.LINE);
                for (int step = 0; step < 9; step++) {
                    g.fill(ix + 1 + step, iy + 4 + step * 2 / 3, ix + 3 + step, iy + 5 + step * 2 / 3, Draw.LINE);
                    g.fill(ix + 17 - step, iy + 4 + step * 2 / 3, ix + 19 - step, iy + 5 + step * 2 / 3, Draw.LINE);
                }
            }
            case 4 -> {
                Draw.box(g, ix + 2, iy + 1, 16, 17, 0xFFB98B55, Draw.INK);
                g.fill(ix + 7, iy, ix + 13, iy + 3, Draw.LINE);
                g.fill(ix + 5, iy + 4, ix + 15, iy + 16, Draw.INK);
                for (int line = 6; line < 13; line += 3) {
                    g.fill(ix + 7, iy + line, ix + 13, iy + line + 1, Draw.LINE);
                }
                g.fill(ix + 11, iy + 12, ix + 14, iy + 15, Draw.ACCENT);
            }
            default -> {
                for (int unit = 0; unit < 3; unit++) {
                    Draw.box(g, ix + 2, iy + unit * 6, 16, 6, Draw.RAISED, Draw.INK);
                    g.fill(ix + 4, iy + unit * 6 + 2, ix + 6, iy + unit * 6 + 4, Draw.ACCENT);
                }
            }
        }
        OsWindow app = apps.get(index);
        String label = app.title.getString();
        if (font.width(label) > ICON_WIDTH) {
            if (OsWindow.inside(mouseX, mouseY, x, y, ICON_WIDTH, ICON_HEIGHT - 2)) {
                tooltip = label;
            }
            label = font.plainSubstrByWidth(label, ICON_WIDTH - 6) + "..";
        }
        g.text(font, label, x + (ICON_WIDTH - font.width(label)) / 2, y + 23, Draw.INK, true);
    }

    /** Width of each taskbar button, by app: as wide as its name, or all cut alike when they do not fit. */
    private int[] taskWidths() {
        int[] widths = new int[apps.size()];
        int count = 0;
        int total = 0;
        for (int i = 0; i < widths.length; i++) {
            if (apps.get(i).open) {
                widths[i] = font.width(apps.get(i).title) + 10;
                count++;
                total += widths[i];
            }
        }
        int room = width - font.width(user + "@" + host) - 12;
        if (total > room) {
            for (int i = 0; i < widths.length; i++) {
                widths[i] = widths[i] == 0 ? 0 : room / count;
            }
        }
        return widths;
    }

    private void taskbar(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int y = height - TASKBAR;
        g.fill(0, y, width, height, Draw.DEEP);
        g.fill(0, y, width, y + 1, Draw.LINE);
        int[] widths = taskWidths();
        int x = 2;
        OsWindow focused = top();
        for (OsWindow window : apps) {
            if (window.open) {
                int w = widths[apps.indexOf(window)];
                boolean over = OsWindow.inside(mouseX, mouseY, x, y + 2, w - 2, TASKBAR - 3);
                g.fill(x, y + 2, x + w - 2, height - 1, over ? Draw.HOVER : window == focused ? Draw.RAISED : Draw.PANEL);
                if (window == focused) {
                    g.fill(x, height - 2, x + w - 2, height - 1, Draw.ACCENT);
                }
                boolean badge = window == messages && messages.unread;
                String name = window.title.getString();
                if (Draw.fit(g, font, name, x + 4, y + 5, w - 8, badge ? Draw.WARNING : Draw.INK) && over) {
                    tooltip = name;
                }
                x += w;
            }
        }
        String who = user + "@" + host;
        Draw.text(g, font, who, width - font.width(who) - 4, y + 5, Draw.ACCENT);
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (state != State.ONLINE || !event.isLeftMouse()) {
            return true;
        }
        escapeWarned = false;
        double mx = event.x();
        double my = event.y();
        if (my >= height - TASKBAR) {
            int[] widths = taskWidths();
            int x = 2;
            for (OsWindow window : apps) {
                if (window.open) {
                    int w = widths[apps.indexOf(window)];
                    if (mx >= x && mx < x + w) {
                        if (window == top()) {
                            window.minimized = true;
                        } else {
                            raise(window);
                        }
                        break;
                    }
                    x += w;
                }
            }
            return true;
        }
        OsWindow window = at(mx, my);
        if (window != null) {
            raise(window);
            held = window;
            moving = false;
            resizing = window.edges(mx, my);
            dragX = (int) mx - window.x;
            dragY = (int) my - window.y;
            if (resizing == 0 && my < window.y + OsWindow.TITLE) {
                int fromRight = window.x + window.width - (int) mx;
                if (fromRight <= 13) {
                    click();
                    if (window.requestClose()) {
                        closeWindow(window);
                    }
                    held = null;
                } else if (fromRight <= 25) {
                    click();
                    window.toggleMaximized(width, height - TASKBAR);
                    held = null;
                } else if (fromRight <= 37) {
                    click();
                    window.minimized = true;
                    held = null;
                } else if (doubleClick) {
                    window.toggleMaximized(width, height - TASKBAR);
                    held = null;
                } else {
                    moving = true;
                }
            } else if (resizing == 0) {
                window.click(event, doubleClick);
            }
            return true;
        }
        for (int i = 0; i < apps.size(); i++) {
            if (OsWindow.inside(mx, my, 2, 4 + i * ICON_HEIGHT, ICON_WIDTH, ICON_HEIGHT - 2)) {
                click();
                launch(apps.get(i));
            }
        }
        return true;
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F, 0.25F));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (held == null) {
            return true;
        }
        int mx = (int) event.x();
        int my = (int) event.y();
        int desktop = height - TASKBAR;
        if (resizing != 0) {
            if ((resizing & OsWindow.LEFT) != 0) {
                int right = held.x + held.width;
                held.x = Math.max(0, Math.min(mx, right - held.minWidth));
                held.width = right - held.x;
            }
            if ((resizing & OsWindow.RIGHT) != 0) {
                held.width = Math.max(held.minWidth, Math.min(mx + 1, width) - held.x);
            }
            if ((resizing & OsWindow.BOTTOM) != 0) {
                held.height = Math.max(held.minHeight, Math.min(my + 1, desktop) - held.y);
            }
            clamp(held);
        } else if (moving) {
            if (held.maximized) {
                // Dragging a maximised window gives it back its size under the mouse
                if (Math.abs(my - dragY) < 4) {
                    return true;
                }
                held.toggleMaximized(width, desktop);
                dragX = held.width / 2;
            }
            held.x = mx - dragX;
            held.y = my - dragY;
            clamp(held);
        } else {
            held.drag(event.x(), event.y());
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        held = null;
        resizing = 0;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        for (int i = stack.size() - 1; i >= 0; i--) {
            OsWindow window = stack.get(i);
            if (!window.minimized && window.contains(x, y)) {
                window.scroll(x, y, (int) -Math.signum(scrollY) * 3);
                break;
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            if (editor.dirty() && !escapeWarned && state == State.ONLINE) {
                escapeWarned = true;
                launch(editor);
                toast(Component.translatable("os.uocraft.unsaved_escape").getString());
            } else {
                onClose();
            }
            return true;
        }
        escapeWarned = false;
        OsWindow focused = top();
        if (state == State.ONLINE && focused != null) {
            focused.key(event);
        }
        // Nothing else may react, so that typing never triggers a key of the game
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        OsWindow focused = top();
        if (state == State.ONLINE && focused != null) {
            focused.type(event);
        }
        return true;
    }
}
