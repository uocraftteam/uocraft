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
        int each = ordered.isEmpty() ? 0 : Math.min(84, (end - start) / ordered.size());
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
            int y = left + 4 + app.ordinal() * 28;
            if (Draw.inside(mouseX, mouseY, left + 1, y - 2, 52, 27)) {
                graphics.fill(left + 1, y - 2, left + 53, y + 25, 0x30FFFFFF);
            }
            Draw.icon(graphics, app, left + 21, y);
            String label = Draw.fit(font, app.title(), 52);
            graphics.text(font, label, left + 27 - font.width(label) / 2, y + 14, Draw.LIGHT, true);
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
            boolean focused = !desktop.windows.isEmpty() && desktop.windows.getLast() == button.window;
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
            graphics.nextStratum();
            // Only the window under the mouse reacts to it
            boolean hovered = window == top;
            window.draw(graphics, font, window == desktop.windows.getLast(), hovered ? mouseX : -1, hovered ? mouseY : -1);
        }
        graphics.nextStratum();
        drawTaskbar(graphics, mouseX, mouseY);
        String notice = desktop.notice();
        if (notice != null) {
            String line = Draw.fit(font, notice, width - 24);
            int x = width - Screens.MARGIN - font.width(line) - 10;
            int y = taskbarY() - 16;
            graphics.fill(x, y, x + font.width(line) + 8, y + 13, Draw.DANGER);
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
            if (Draw.inside(mouseX, mouseY, window.x, window.y, window.width, window.height)) {
                return window;
            }
        }
        return null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse()) {
            return true;
        }
        double mouseX = event.x();
        double mouseY = event.y();
        if (mouseY >= taskbarY()) {
            for (App app : App.values()) {
                if (Draw.inside(mouseX, mouseY, launcherX(app), taskbarY(), 16, Screens.TASKBAR_HEIGHT)) {
                    desktop.launch(app);
                }
            }
            for (TaskButton button : taskButtons()) {
                if (mouseX >= button.x && mouseX < button.x + button.width) {
                    desktop.focus(button.window);
                }
            }
            return true;
        }
        Window window = windowAt(mouseX, mouseY);
        if (window == null) {
            for (App app : App.values()) {
                if (Draw.inside(mouseX, mouseY, Screens.MARGIN + 1, Screens.MARGIN + 2 + app.ordinal() * 28, 52, 27)) {
                    desktop.launch(app);
                }
            }
            return true;
        }
        desktop.focus(window);
        if (mouseY >= window.y + Window.TITLE_HEIGHT) {
            window.click(font, mouseX, mouseY, doubleClick);
        } else if (mouseX >= window.x + window.width - 12) {
            desktop.close(window);
        } else if (mouseX >= window.x + window.width - 24 || doubleClick) {
            maximize(window);
        } else {
            dragged = window;
            dragX = mouseX - window.x;
            dragY = mouseY - window.y;
        }
        return true;
    }

    /** Where a window was before it was maximized. */
    private final java.util.Map<Window, int[]> restore = new java.util.WeakHashMap<>();

    private void maximize(Window window) {
        if (window.maximized) {
            window.maximized = false;
            int[] old = restore.getOrDefault(window, new int[]{Screens.MARGIN + 44, Screens.MARGIN + 6, 260, 150});
            window.x = old[0];
            window.y = old[1];
            window.width = old[2];
            window.height = old[3];
        } else {
            restore.put(window, new int[]{window.x, window.y, window.width, window.height});
            window.maximized = true;
        }
        desktop.clamp(window);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragged != null && !dragged.maximized) {
            dragged.x = (int) Math.round(event.x() - dragX);
            dragged.y = (int) Math.round(event.y() - dragY);
            desktop.clamp(dragged);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragged = null;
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
            onClose();
            return true;
        }
        if (!desktop.windows.isEmpty()) {
            desktop.windows.getLast().key(event);
        }
        // Nothing else reacts to keys while the computer is open: typing an E does not close it
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!desktop.windows.isEmpty() && event.isAllowedChatCharacter()) {
            desktop.windows.getLast().type(event.codepointAsString());
        }
        return true;
    }
}
