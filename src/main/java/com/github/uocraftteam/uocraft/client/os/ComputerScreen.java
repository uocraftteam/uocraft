package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.network.ComputerActionPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The monitor of a computer: a desktop with icons, windows and a task bar. */
public final class ComputerScreen extends Screen {
    private final Desktop desktop;
    private @Nullable Window dragged;
    private double dragX;
    private double dragY;
    private static final int LEFT = 1;
    private static final int RIGHT = 2;
    private static final int BOTTOM = 4;
    private @Nullable Window resized;
    private int resizing;
    /** The window whose inside was clicked, while the button is held. */
    private @Nullable Window pressed;
    /** Escape with unsaved text has to be pressed twice. */
    private boolean escapeWarned;

    public ComputerScreen(Desktop desktop) {
        super(Component.translatable("block.uocraft.computer"));
        this.desktop = desktop;
    }

    public Desktop desktop() {
        return desktop;
    }

    @Override
    protected void init() {
        desktop.resize(width - Screens.MARGIN * 2, height - Screens.MARGIN * 2 - Screens.TASKBAR_HEIGHT);
        // Without this no characters are received
        minecraft.onTextInputFocusChange(this, true);
    }

    @Override
    public void removed() {
        minecraft.onTextInputFocusChange(this, false);
        if (minecraft.getConnection() != null) {
            desktop.send(ComputerActionPayload.Action.CLOSE);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false; // The programs go on running
    }

    @Override
    public void tick() {
        // Closed if the computer is broken, loses a part or is left behind
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        BlockState state = minecraft.level.getBlockState(desktop.pos());
        if (!(state.getBlock() instanceof ComputerBlock) || !ComputerBlock.isComplete(state) || !minecraft.player.isAlive()
                || !minecraft.player.isWithinBlockInteractionRange(desktop.pos(), 4.0)) {
            onClose();
            return;
        }
        desktop.tick();
    }

    private int taskbarY() {
        return height - Screens.MARGIN - Screens.TASKBAR_HEIGHT;
    }

    private static int iconY(App app) {
        return Screens.MARGIN + 4 + app.ordinal() * 28;
    }

    private int launcherX(App app) {
        return Screens.MARGIN + 3 + app.ordinal() * 16;
    }

    /** Buttons of the open windows, in an order that does not change with the focus. */
    private record TaskButton(Window window, int x, int width) {
    }

    private List<TaskButton> taskButtons() {
        List<Window> ordered = new ArrayList<>(desktop.windows);
        ordered.sort(java.util.Comparator.comparingInt((Window window) -> window.app.ordinal())
                .thenComparingInt(System::identityHashCode));
        List<TaskButton> buttons = new ArrayList<>();
        int start = launcherX(App.TERMINAL) + App.values().length * 16 + 6;
        int end = width - Screens.MARGIN - statusWidth() - 6;
        int each = ordered.isEmpty() ? 0 : Math.clamp((end - start) / ordered.size(), 14, 84);
        for (int i = 0; i < ordered.size(); i++) {
            buttons.add(new TaskButton(ordered.get(i), start + i * each, each - 2));
        }
        return buttons;
    }

    private int statusWidth() {
        return font.width(desktop.state().hostname()) + 14;
    }

    private void drawDesktop(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int left = Screens.MARGIN;
        int right = width - Screens.MARGIN;
        graphics.fill(0, 0, width, height, Draw.BEZEL);
        graphics.fillGradient(left, left, right, height - Screens.MARGIN, Draw.DESKTOP_TOP, Draw.DESKTOP_BOTTOM);
        for (App app : App.values()) {
            int y = iconY(app);
            if (Draw.inside(mouseX, mouseY, left + 1, y - 2, Screens.ICON_COLUMN, 27)) {
                graphics.fill(left + 1, y - 2, left + 1 + Screens.ICON_COLUMN, y + 25, 0x30FFFFFF);
            }
            Draw.icon(graphics, app, left + Screens.ICON_COLUMN / 2 - 5, y);
            String label = Draw.fit(font, app.title(), Screens.ICON_COLUMN);
            if (!label.equals(app.title()) && windowAt(mouseX, mouseY) == null
                    && Draw.inside(mouseX, mouseY, left + 1, y - 2, Screens.ICON_COLUMN, 27)) {
                graphics.setTooltipForNextFrame(font, Component.literal(app.title()), mouseX, mouseY);
            }
            graphics.text(font, label, left + 1 + Screens.ICON_COLUMN / 2 - font.width(label) / 2, y + 14, Draw.LIGHT, true);
        }
    }

    private void drawTaskbar(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int y = taskbarY();
        int right = width - Screens.MARGIN;
        graphics.fill(Screens.MARGIN, y, right, y + Screens.TASKBAR_HEIGHT, Draw.TASKBAR);
        graphics.fill(Screens.MARGIN, y, right, y + 1, 0x40FFFFFF);
        for (App app : App.values()) {
            int x = launcherX(app);
            boolean hovered = Draw.inside(mouseX, mouseY, x, y + 1, 15, 15);
            if (hovered) {
                graphics.fill(x, y + 1, x + 15, y + 15, 0x40FFFFFF);
                graphics.setTooltipForNextFrame(font, Component.literal(app.title()), mouseX, mouseY);
            }
            Draw.icon(graphics, app, x + 1, y + 2);
        }
        for (TaskButton button : taskButtons()) {
            boolean focused = desktop.focused() == button.window;
            if (Draw.inside(mouseX, mouseY, button.x, y + 2, button.width, 12)) {
                graphics.setTooltipForNextFrame(font, Component.literal(button.window.title()), mouseX, mouseY);
            }
            graphics.fill(button.x, y + 2, button.x + button.width, y + 14, focused ? Draw.TITLE : 0xFF2A3342);
            Draw.icon(graphics, button.window.app, button.x + 1, y + 2);
            if (button.width >= 40) {
                graphics.text(font, Draw.fit(font, button.window.title(), button.width - 17), button.x + 15, y + 4, Draw.LIGHT, false);
            } else if (button.window instanceof TerminalWindow terminal) {
                graphics.text(font, Integer.toString(terminal.id), button.x + 15, y + 4, Draw.LIGHT, false);
            }
        }

        boolean online = desktop.state().online();
        int status = right - statusWidth();
        graphics.fill(status + 2, y + 6, status + 6, y + 10, online ? Draw.ACCENT : Draw.DANGER);
        graphics.text(font, desktop.state().hostname(), status + 9, y + 4, Draw.LIGHT, false);
        if (Draw.inside(mouseX, mouseY, status, y, statusWidth(), Screens.TASKBAR_HEIGHT)) {
            List<Component> lines = new ArrayList<>();
            if (online) {
                lines.add(Component.translatable(Draw.key("network"), desktop.state().peers().size() + 1));
                desktop.state().peers().stream().limit(8).forEach(peer -> lines.add(Component.literal(peer)));
            } else {
                lines.add(Component.translatable(Draw.key("no_network")));
            }
            graphics.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        drawDesktop(graphics, mouseX, mouseY);
        Window top = windowAt(mouseX, mouseY);
        for (Window window : desktop.windows) {
            if (window.minimized) {
                continue;
            }
            graphics.nextStratum();
            // Only the window under the mouse reacts to it
            boolean hovered = window == top;
            window.draw(graphics, font, window == desktop.focused(), hovered ? mouseX : -1, hovered ? mouseY : -1);
        }
        graphics.nextStratum();
        drawTaskbar(graphics, mouseX, mouseY);
        String notice = desktop.notice();
        if (notice != null) {
            String line = Draw.fit(font, notice, width - 24);
            int x = width - Screens.MARGIN - font.width(line) - 10;
            int y = taskbarY() - 16;
            graphics.fill(x, y, x + font.width(line) + 8, y + 13, desktop.goodNews() ? 0xFF2E8B6A : Draw.DANGER);
            graphics.text(font, line, x + 4, y + 3, Draw.LIGHT, false);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        // The desktop covers everything
    }

    private @Nullable Window windowAt(double mouseX, double mouseY) {
        for (int i = desktop.windows.size() - 1; i >= 0; i--) {
            Window window = desktop.windows.get(i);
            if (!window.minimized && Draw.inside(mouseX, mouseY, window.x, window.y, window.width, window.height)) {
                return window;
            }
        }
        return null;
    }

    /** The edges of the window under the mouse that a drag would move. */
    private static int edges(Window window, double mouseX, double mouseY) {
        if (window.maximized || mouseY < window.y + Window.TITLE_HEIGHT) {
            return 0;
        }
        boolean corner = mouseY >= window.y + window.height - 8;
        int reach = corner ? 8 : 3;
        int edges = 0;
        if (mouseX < window.x + reach) {
            edges |= LEFT;
        }
        if (mouseX >= window.x + window.width - reach) {
            edges |= RIGHT;
        }
        // Near a side edge the bottom one reaches further, to make corners easy to catch
        if (mouseY >= window.y + window.height - (edges != 0 ? 8 : 3)) {
            edges |= BOTTOM;
        }
        return edges;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse()) {
            return true;
        }
        double mouseX = event.x();
        double mouseY = event.y();
        escapeWarned = false;
        if (mouseY >= taskbarY()) {
            for (App app : App.values()) {
                if (Draw.inside(mouseX, mouseY, launcherX(app), taskbarY(), 16, Screens.TASKBAR_HEIGHT)) {
                    Draw.clickSound();
                    desktop.launch(app);
                }
            }
            for (TaskButton button : taskButtons()) {
                if (mouseX >= button.x && mouseX < button.x + button.width) {
                    Draw.clickSound();
                    if (button.window == desktop.focused()) {
                        desktop.minimize(button.window);
                    } else {
                        desktop.focus(button.window);
                    }
                }
            }
            return true;
        }
        Window window = windowAt(mouseX, mouseY);
        if (window == null) {
            for (App app : App.values()) {
                if (Draw.inside(mouseX, mouseY, Screens.MARGIN + 1, iconY(app) - 2, Screens.ICON_COLUMN, 27)) {
                    Draw.clickSound();
                    desktop.launch(app);
                }
            }
            return true;
        }
        desktop.focus(window);
        int edges = edges(window, mouseX, mouseY);
        if (edges != 0) {
            resized = window;
            resizing = edges;
        } else if (mouseY >= window.y + Window.TITLE_HEIGHT) {
            pressed = window;
            window.click(font, mouseX, mouseY, doubleClick);
        } else if (mouseX >= window.x + window.width - 12) {
            Draw.clickSound();
            desktop.close(window);
        } else if (mouseX >= window.x + window.width - 24) {
            Draw.clickSound();
            window.toggleMaximized();
        } else if (mouseX >= window.x + window.width - Window.BUTTONS) {
            Draw.clickSound();
            desktop.minimize(window);
        } else if (doubleClick) {
            window.toggleMaximized();
        } else {
            dragged = window;
            dragX = mouseX - window.x;
            dragY = mouseY - window.y;
        }
        return true;
    }

    private void resize(Window window, double mouseX, double mouseY) {
        int limitRight = Screens.MARGIN + desktop.width();
        int limitBottom = Screens.MARGIN + desktop.height();
        int minWidth = Math.min(window.app.minWidth, desktop.width());
        int minHeight = Math.min(window.app.minHeight, desktop.height());
        int mx = (int) Math.round(mouseX);
        if ((resizing & LEFT) != 0) {
            int right = window.x + window.width;
            window.x = Math.clamp(mx, Screens.MARGIN, Math.max(Screens.MARGIN, right - minWidth));
            window.width = right - window.x;
        }
        if ((resizing & RIGHT) != 0) {
            window.width = Math.clamp(mx - window.x + 1, minWidth, Math.max(minWidth, limitRight - window.x));
        }
        if ((resizing & BOTTOM) != 0) {
            int size = (int) Math.round(mouseY) - window.y + 1;
            window.height = Math.clamp(size, minHeight, Math.max(minHeight, limitBottom - window.y));
        }
        desktop.clamp(window);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (resized != null) {
            resize(resized, event.x(), event.y());
        } else if (dragged != null && !dragged.maximized) {
            dragged.x = (int) Math.round(event.x() - dragX);
            dragged.y = (int) Math.round(event.y() - dragY);
            desktop.clamp(dragged);
        } else if (pressed != null) {
            pressed.drag(font, event.x(), event.y());
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragged = null;
        resized = null;
        pressed = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        Window window = windowAt(x, y);
        if (window != null) {
            window.scroll(scrollY);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            if (desktop.unsaved() && !escapeWarned) {
                escapeWarned = true;
                desktop.warn(Draw.text("leave_unsaved"));
            } else {
                onClose();
            }
            return true;
        }
        escapeWarned = false;
        Window window = desktop.focused();
        if (window != null) {
            window.key(event);
        }
        // Nothing else reacts to keys while the computer is open: typing an E does not close it
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        Window window = desktop.focused();
        if (window != null && event.isAllowedChatCharacter()) {
            window.type(event.codepointAsString());
        }
        return true;
    }
}
