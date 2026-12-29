package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.ComputerServer;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The operating system of a computer: a desktop with windows. It only shows what the server says. */
public final class OsScreen extends Screen {
    private static final int TASKBAR = 14;
    private static final int ICON_WIDTH = 60;
    private static final int ICON_HEIGHT = 28;
    /** How close to a border the mouse grabs it. */
    private static final int GRAB = 3;
    private static final int LEFT = 1;
    private static final int RIGHT = 2;
    private static final int BOTTOM = 4;
    private static final long TOAST_MILLIS = 5000;

    /** A button of a dialog. */
    record Choice(String label, Runnable action) {
    }

    private record Dialog(String message, List<Choice> choices) {
    }

    /** What is remembered of a window while the screen is closed. */
    private record Saved(Program program, Area bounds, boolean maximized, boolean minimized, int layer, @Nullable Object state) {
    }

    private static final Map<String, List<Saved>> REMEMBERED = new HashMap<>();

    private final BlockPos pos;
    /** Back to front: the last one is the focused one. */
    private final List<OsWindow> windows = new ArrayList<>();
    /** In the order they were opened, for the task bar. */
    private final List<OsWindow> tasks = new ArrayList<>();
    private String prompt;
    private String host;
    private String address;
    private int unread;
    private boolean opened;
    private @Nullable Dialog dialog;
    private String toast = "";
    private long toastUntil;

    private @Nullable OsWindow grabbed;
    /** The borders being dragged, 0 if the window is being moved or its content is what is dragged. */
    private int edges;
    private boolean moving;
    private double grabX;
    private double grabY;
    private Area grabbedBounds = Area.NONE;

    OsScreen(ComputerReply opening) {
        super(Component.translatable("gui.uocraft.os.title"));
        this.pos = opening.pos();
        this.prompt = opening.title();
        this.host = opening.host();
        this.address = opening.ip();
        this.unread = opening.lines().isEmpty() ? 0 : Integer.parseInt(opening.lines().getFirst());
    }

    static void forgetAll() {
        REMEMBERED.clear();
    }

    @Override
    public Font getFont() {
        return font;
    }

    String prompt() {
        return prompt;
    }

    void send(ComputerRequest.Op op, String argument, String data) {
        if (op == ComputerRequest.Op.CHAT_OPEN) {
            toast = "";
            unread = 0;
        }
        ClientPacketDistributor.sendToServer(new ComputerRequest(pos, op, argument, data));
    }

    void clickSound() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F, 0.25F));
    }

    void dialog(String message, Choice... choices) {
        dialog = new Dialog(message, List.of(choices));
    }

    void receive(ComputerReply reply) {
        if (!reply.pos().equals(pos)) {
            return;
        }
        host = reply.host();
        address = reply.ip();
        if (reply.kind() == ComputerReply.Kind.NOTIFY) {
            OsWindow chat = window(Program.CHAT);
            if (chat != null && !chat.minimized) {
                send(ComputerRequest.Op.CHAT_OPEN, "", "");
            } else {
                unread++;
                showToast(reply.title() + ": " + String.join(" ", reply.lines()));
            }
            return;
        }
        if (reply.kind() == ComputerReply.Kind.OUTPUT || reply.kind() == ComputerReply.Kind.CLEAR) {
            prompt = reply.title();
        }
        List.copyOf(windows).forEach(window -> window.receive(reply));
    }

    private void showToast(String text) {
        toast = text;
        toastUntil = Util.getMillis() + TOAST_MILLIS;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, 1.6F, 0.2F));
    }

    Area desktop() {
        return new Area(0, 0, width, height - TASKBAR);
    }

    private @Nullable OsWindow window(Program program) {
        return windows.stream().filter(window -> window.program == program).findFirst().orElse(null);
    }

    /** Brings the window of a program to the front, opening it if needed. */
    private OsWindow show(Program program) {
        OsWindow window = window(program);
        if (window == null) {
            window = program.create(this);
            Area desktop = desktop();
            int width = Math.min(program.width, desktop.width() - 4);
            int height = Math.min(program.height, desktop.height() - 4);
            int step = windows.size() * 14;
            window.bounds = new Area(Math.max(0, Math.min(ICON_WIDTH + 6 + step, desktop.width() - width)),
                    Math.max(0, Math.min(4 + step, desktop.height() - height)), width, height);
            tasks.add(window);
        }
        window.minimized = false;
        focus(window);
        return window;
    }

    void edit(String path) {
        ((EditorWindow) show(Program.EDITOR)).open(path);
    }

    void browse(String url) {
        ((BrowserWindow) show(Program.BROWSER)).visit(url);
    }

    void terminal(String command) {
        ((TerminalWindow) show(Program.TERMINAL)).run(command);
    }

    private void focus(OsWindow window) {
        windows.remove(window);
        windows.add(window);
    }

    private @Nullable OsWindow focused() {
        for (int i = windows.size() - 1; i >= 0; i--) {
            if (!windows.get(i).minimized) {
                return windows.get(i);
            }
        }
        return null;
    }

    /** Keeps a window reachable: never bigger than the desktop, and never outside of it. */
    private Area inside(Program program, Area bounds) {
        Area desktop = desktop();
        int width = Math.clamp(bounds.width(), Math.min(program.minWidth, desktop.width()), desktop.width());
        int height = Math.clamp(bounds.height(), Math.min(program.minHeight, desktop.height()), desktop.height());
        return new Area(Math.clamp(bounds.x(), 0, desktop.width() - width),
                Math.clamp(bounds.y(), 0, desktop.height() - height), width, height);
    }

    private String key() {
        return (minecraft.level == null ? "" : minecraft.level.dimension().toString()) + pos.asLong();
    }

    @Override
    protected void init() {
        minecraft.textInputManager().startTextInput(this);
        if (!opened) {
            opened = true;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, 1.0F, 0.15F));
            restoreWindows();
            if (unread > 0) {
                showToast(OsWindow.translate("unread", unread));
            }
        }
        windows.forEach(window -> window.bounds = inside(window.program, window.bounds));
        grabbed = null;
    }

    private void restoreWindows() {
        List<Saved> saved = REMEMBERED.getOrDefault(key(), List.of());
        Map<Integer, OsWindow> layers = new java.util.TreeMap<>();
        for (Saved entry : saved) {
            OsWindow window = entry.program().create(this);
            window.bounds = entry.bounds();
            window.maximized = entry.maximized();
            window.minimized = entry.minimized();
            if (entry.state() != null) {
                window.restore(entry.state());
            }
            tasks.add(window);
            layers.put(entry.layer(), window);
        }
        windows.addAll(layers.values());
    }

    @Override
    public void removed() {
        minecraft.textInputManager().stopTextInput(this);
        REMEMBERED.put(key(), tasks.stream()
                .map(window -> new Saved(window.program, window.bounds, window.maximized, window.minimized,
                        windows.indexOf(window), window.save()))
                .toList());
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

    private Area icon(Program program) {
        return new Area(2, 2 + program.ordinal() * ICON_HEIGHT, ICON_WIDTH, ICON_HEIGHT - 1);
    }

    private Area task(int index) {
        int room = width - 4 - font.width(status()) - 14;
        int size = Math.clamp(room / Math.max(1, tasks.size()), 16, 74);
        return new Area(2 + index * size, height - TASKBAR + 1, size - 2, Theme.BUTTON);
    }

    private String status() {
        return address.isEmpty() ? host + "  " + OsWindow.translate("offline") : host + "  " + address;
    }

    private Area dialogArea() {
        int width = Math.min(230, this.width - 20);
        return new Area((this.width - width) / 2, (height - 70) / 2, width, 70);
    }

    private Area choice(Dialog dialog, int index) {
        Area area = dialogArea();
        int width = (area.width() - 8) / dialog.choices().size();
        return new Area(area.x() + 4 + index * width, area.bottom() - 18, width - 4, Theme.BUTTON);
    }

    private Area toastArea() {
        int width = Math.min(170, this.width - 8);
        return new Area(this.width - width - 4, height - TASKBAR - 30, width, 26);
    }

    private boolean toastShown() {
        return !toast.isEmpty() && Util.getMillis() < toastUntil;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fillGradient(0, 0, width, height, Theme.DESKTOP_TOP, Theme.DESKTOP_BOTTOM);
    }

    /** The window under the mouse that is on top. */
    private @Nullable OsWindow windowAt(double x, double y) {
        for (int i = windows.size() - 1; i >= 0; i--) {
            OsWindow window = windows.get(i);
            if (!window.minimized && window.frame().contains(x, y)) {
                return window;
            }
        }
        return null;
    }

    private int edgesAt(OsWindow window, double x, double y) {
        Area frame = window.frame();
        if (window.maximized || x < frame.x() - GRAB || x >= frame.right() + GRAB
                || y < frame.y() + OsWindow.TITLE_BAR || y >= frame.bottom() + GRAB) {
            return 0;
        }
        int found = 0;
        if (x < frame.x() + GRAB) {
            found |= LEFT;
        }
        // The corner with the grip is bigger
        boolean corner = x >= frame.right() - 8 && y >= frame.bottom() - 8;
        if (x >= frame.right() - GRAB || corner) {
            found |= RIGHT;
        }
        if (y >= frame.bottom() - GRAB || corner) {
            found |= BOTTOM;
        }
        return found;
    }

    /** The window whose border is under the mouse, if no other window covers it. */
    private @Nullable OsWindow borderAt(double x, double y) {
        for (int i = windows.size() - 1; i >= 0; i--) {
            OsWindow window = windows.get(i);
            if (!window.minimized) {
                if (edgesAt(window, x, y) != 0) {
                    return window;
                }
                if (window.frame().contains(x, y)) {
                    return null;
                }
            }
        }
        return null;
    }

    private void cursor(GuiGraphicsExtractor graphics, int borders) {
        boolean sideways = (borders & (LEFT | RIGHT)) != 0;
        boolean downwards = (borders & BOTTOM) != 0;
        if (sideways || downwards) {
            graphics.requestCursor(sideways && downwards ? CursorTypes.RESIZE_ALL
                    : sideways ? CursorTypes.RESIZE_EW : CursorTypes.RESIZE_NS);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = dialog == null ? graphics.mouseX() : -1000;
        int mouseY = dialog == null ? graphics.mouseY() : -1000;
        OsWindow under = windowAt(mouseX, mouseY);
        for (Program program : Program.values()) {
            Area area = icon(program);
            boolean hovered = under == null && area.contains(mouseX, mouseY);
            if (hovered) {
                graphics.fill(area.x(), area.y(), area.right(), area.bottom(), 0x30FFFFFF);
            }
            program.icon.draw(graphics, area.x() + (area.width() - Icon.WIDTH) / 2, area.y() + 3);
            String label = OsWindow.translate(program.key);
            int labelWidth = Math.min(font.width(label), area.width());
            Theme.label(graphics, font, label, area.x() + (area.width() - labelWidth) / 2, area.y() + 17, area.width(),
                    Theme.TEXT, hovered ? mouseX : -1000, mouseY);
            if (program == Program.CHAT && unread > 0) {
                graphics.fill(area.x() + 36, area.y() + 1, area.x() + 45, area.y() + 10, Theme.BAD);
                Theme.text(graphics, font, String.valueOf(Math.min(9, unread)), area.x() + 38, area.y() + 2, Theme.TEXT);
            }
        }

        OsWindow focused = focused();
        for (OsWindow window : windows) {
            if (!window.minimized) {
                graphics.nextStratum();
                boolean reached = window == under;
                window.draw(graphics, reached ? mouseX : -1000, reached ? mouseY : -1000, window == focused && dialog == null);
            }
        }
        if (grabbed != null && edges != 0) {
            cursor(graphics, edges);
        } else {
            OsWindow border = borderAt(mouseX, mouseY);
            if (border != null) {
                cursor(graphics, edgesAt(border, mouseX, mouseY));
            }
        }

        graphics.nextStratum();
        graphics.fill(0, height - TASKBAR, width, height, Theme.BAR);
        for (int i = 0; i < tasks.size(); i++) {
            OsWindow window = tasks.get(i);
            Area area = task(i);
            graphics.fill(area.x(), area.y(), area.right(), area.bottom(), window == focused ? Theme.TITLE_FOCUSED : Theme.PANEL);
            window.program.icon.draw(graphics, area.x() + 1, area.y() + 1);
            if (area.width() > 30) {
                Theme.label(graphics, font, window.title(), area.x() + 15, area.y() + 2, area.width() - 16,
                        window.minimized ? Theme.MUTED : Theme.TEXT, mouseX, mouseY);
            } else if (area.contains(mouseX, mouseY)) {
                graphics.setTooltipForNextFrame(Component.literal(window.title()), mouseX, mouseY);
            }
        }
        String status = status();
        int x = width - 4 - font.width(status);
        Theme.text(graphics, font, status, x, height - TASKBAR + 3, address.isEmpty() ? Theme.MUTED : Theme.TEXT);
        graphics.fill(x - 9, height - TASKBAR + 4, x - 4, height - TASKBAR + 9, address.isEmpty() ? Theme.BAD : Theme.GOOD);

        if (toastShown()) {
            Area area = toastArea();
            graphics.nextStratum();
            graphics.fill(area.x(), area.y(), area.right(), area.bottom(), Theme.PANEL);
            graphics.outline(area.x(), area.y(), area.width(), area.height(), Theme.ACCENT);
            Program.CHAT.icon.draw(graphics, area.x() + 4, area.y() + 7);
            Theme.label(graphics, font, OsWindow.translate("new_message"), area.x() + 20, area.y() + 4, area.width() - 24,
                    Theme.ACCENT, mouseX, mouseY);
            Theme.label(graphics, font, toast, area.x() + 20, area.y() + 15, area.width() - 24, Theme.TEXT, mouseX, mouseY);
        }

        if (dialog != null) {
            Area area = dialogArea();
            graphics.nextStratum();
            graphics.fill(0, 0, width, height, 0x80000000);
            graphics.fill(area.x(), area.y(), area.right(), area.bottom(), Theme.WINDOW);
            graphics.outline(area.x(), area.y(), area.width(), area.height(), Theme.WARNING);
            graphics.textWithWordWrap(font, Component.literal(dialog.message()), area.x() + 8, area.y() + 8, area.width() - 16,
                    Theme.TEXT, false);
            for (int i = 0; i < dialog.choices().size(); i++) {
                Theme.button(graphics, font, choice(dialog, i), dialog.choices().get(i).label(), graphics.mouseX(), graphics.mouseY());
            }
        }
    }

    private void close(OsWindow window) {
        windows.remove(window);
        tasks.remove(window);
    }

    private void requestClose(OsWindow window) {
        if (window instanceof EditorWindow editor && editor.dirty()) {
            focus(editor);
            dialog(OsWindow.translate("unsaved_question"),
                    new Choice(OsWindow.translate("save"), () -> editor.writeThen(() -> close(editor))),
                    new Choice(OsWindow.translate("discard"), () -> close(editor)),
                    new Choice(OsWindow.translate("cancel"), () -> {
                    }));
        } else {
            close(window);
        }
    }

    private void requestExit() {
        if (window(Program.EDITOR) instanceof EditorWindow editor && editor.dirty()) {
            editor.minimized = false;
            focus(editor);
            dialog(OsWindow.translate("unsaved_question"),
                    new Choice(OsWindow.translate("save"), () -> editor.writeThen(this::onClose)),
                    new Choice(OsWindow.translate("discard"), () -> {
                        editor.discard();
                        onClose();
                    }),
                    new Choice(OsWindow.translate("cancel"), () -> {
                    }));
        } else {
            onClose();
        }
    }

    private void grab(OsWindow window, double x, double y) {
        grabbed = window;
        grabX = x;
        grabY = y;
        grabbedBounds = window.bounds;
        edges = 0;
        moving = false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse()) {
            return true;
        }
        double x = event.x();
        double y = event.y();
        if (dialog != null) {
            Dialog asked = dialog;
            for (int i = 0; i < asked.choices().size(); i++) {
                if (choice(asked, i).contains(x, y)) {
                    clickSound();
                    dialog = null;
                    asked.choices().get(i).action().run();
                    break;
                }
            }
            return true;
        }
        if (toastShown() && toastArea().contains(x, y)) {
            toast = "";
            clickSound();
            boolean existed = window(Program.CHAT) != null;
            show(Program.CHAT);
            if (existed) {
                send(ComputerRequest.Op.CHAT_OPEN, "", "");
            }
            return true;
        }
        if (y >= height - TASKBAR) {
            for (int i = 0; i < tasks.size(); i++) {
                if (task(i).contains(x, y)) {
                    clickSound();
                    OsWindow window = tasks.get(i);
                    if (window == focused()) {
                        window.minimized = true;
                    } else {
                        show(window.program);
                        if (window.program == Program.CHAT && unread > 0) {
                            send(ComputerRequest.Op.CHAT_OPEN, "", "");
                        }
                    }
                    break;
                }
            }
            return true;
        }
        OsWindow border = borderAt(x, y);
        if (border != null) {
            focus(border);
            grab(border, x, y);
            edges = edgesAt(border, x, y);
            return true;
        }
        OsWindow window = windowAt(x, y);
        if (window != null) {
            focus(window);
            if (window.closeButton().contains(x, y)) {
                clickSound();
                requestClose(window);
            } else if (window.minimizeButton().contains(x, y)) {
                clickSound();
                window.minimized = true;
            } else if (window.maximizeButton().contains(x, y)
                    || doubleClick && y < window.frame().y() + OsWindow.TITLE_BAR) {
                window.maximized = !window.maximized;
            } else if (y < window.frame().y() + OsWindow.TITLE_BAR) {
                if (!window.maximized) {
                    grab(window, x, y);
                    moving = true;
                }
            } else if (window.content().contains(x, y)) {
                grab(window, x, y);
                window.click(window.content(), x, y, doubleClick);
            }
            return true;
        }
        for (Program program : Program.values()) {
            if (icon(program).contains(x, y)) {
                clickSound();
                boolean existed = window(program) != null;
                show(program);
                if (program == Program.CHAT && existed) {
                    send(ComputerRequest.Op.CHAT_OPEN, "", "");
                }
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (grabbed == null || dialog != null) {
            return true;
        }
        Area start = grabbedBounds;
        int moveX = (int) Math.round(event.x() - grabX);
        int moveY = (int) Math.round(event.y() - grabY);
        Area desktop = desktop();
        if (edges != 0) {
            int minWidth = Math.min(grabbed.program.minWidth, desktop.width());
            int minHeight = Math.min(grabbed.program.minHeight, desktop.height());
            int left = start.x();
            int right = start.right();
            int bottom = start.bottom();
            if ((edges & LEFT) != 0) {
                left = Math.clamp(left + moveX, 0, Math.max(0, right - minWidth));
            }
            if ((edges & RIGHT) != 0) {
                right = Math.clamp(right + moveX, left + minWidth, Math.max(left + minWidth, desktop.width()));
            }
            if ((edges & BOTTOM) != 0) {
                bottom = Math.clamp(bottom + moveY, start.y() + minHeight, Math.max(start.y() + minHeight, desktop.height()));
            }
            grabbed.bounds = new Area(left, start.y(), right - left, bottom - start.y());
        } else if (moving) {
            // Part of the title bar always stays on the desktop, with its buttons or its name to grab it back
            int x = Math.clamp(start.x() + moveX, 40 - start.width(), desktop.width() - 40);
            int y = Math.clamp(start.y() + moveY, 0, desktop.height() - OsWindow.TITLE_BAR);
            grabbed.bounds = new Area(x, y, start.width(), start.height());
        } else {
            grabbed.drag(grabbed.content(), event.x(), event.y());
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        grabbed = null;
        edges = 0;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        OsWindow window = windowAt(x, y);
        if (window != null && dialog == null && scrollY != 0) {
            window.scroll(scrollY > 0 ? -3 : 3);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            if (dialog != null) {
                dialog = null;
            } else {
                requestExit();
            }
        } else if (dialog == null && focused() != null) {
            focused().key(event);
        }
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        OsWindow focused = focused();
        if (dialog == null && focused != null) {
            focused.type(event.codepointAsString());
        }
        return true;
    }
}
