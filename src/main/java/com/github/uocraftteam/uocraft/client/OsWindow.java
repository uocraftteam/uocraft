package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** A window of the desktop: the frame is the same for all, each program fills the inside. */
abstract sealed class OsWindow permits TerminalWindow, FilesWindow, EditorWindow, BrowserWindow, NetworkWindow, ChatWindow {
    static final int TITLE_BAR = 12;
    static final int LINE = 10;

    final OsScreen os;
    final Font font;
    final Program program;
    /** Where it is when not maximized. */
    Area bounds;
    boolean maximized;
    boolean minimized;

    OsWindow(OsScreen os, Program program) {
        this.os = os;
        this.font = os.getFont();
        this.program = program;
        this.bounds = new Area(0, 0, program.width, program.height);
    }

    String title() {
        return translate(program.key);
    }

    static String translate(String key, Object... arguments) {
        return Component.translatable("gui.uocraft.os." + key, arguments).getString();
    }

    void send(ComputerRequest.Op op, String argument, String data) {
        os.send(op, argument, data);
    }

    /** Whether a click is on a button, with its sound. */
    boolean hit(Area button, double x, double y) {
        if (button.contains(x, y)) {
            os.clickSound();
            return true;
        }
        return false;
    }

    Area frame() {
        return maximized ? os.desktop() : bounds;
    }

    Area content() {
        Area frame = frame();
        return new Area(frame.x() + 1, frame.y() + TITLE_BAR + 1, frame.width() - 2, frame.height() - TITLE_BAR - 2);
    }

    Area closeButton() {
        Area frame = frame();
        return new Area(frame.right() - 12, frame.y() + 1, 11, 11);
    }

    Area maximizeButton() {
        Area frame = frame();
        return new Area(frame.right() - 24, frame.y() + 1, 11, 11);
    }

    Area minimizeButton() {
        Area frame = frame();
        return new Area(frame.right() - 36, frame.y() + 1, 11, 11);
    }

    final void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean focused) {
        Area frame = frame();
        graphics.fill(frame.x() + 2, frame.y() + 2, frame.right() + 2, frame.bottom() + 2, 0x60000000);
        graphics.fill(frame.x(), frame.y(), frame.right(), frame.bottom(), Theme.WINDOW);
        graphics.fill(frame.x(), frame.y(), frame.right(), frame.y() + TITLE_BAR + 1, focused ? Theme.TITLE_FOCUSED : Theme.TITLE);
        graphics.outline(frame.x(), frame.y(), frame.width(), frame.height(), focused ? Theme.BORDER_FOCUSED : Theme.BORDER);
        program.icon.draw(graphics, frame.x() + 2, frame.y() + 1);
        Theme.label(graphics, font, title(), frame.x() + 17, frame.y() + 3, frame.width() - 56, Theme.TEXT, mouseX, mouseY);

        for (Area button : new Area[]{minimizeButton(), maximizeButton()}) {
            if (button.contains(mouseX, mouseY)) {
                graphics.fill(button.x(), button.y(), button.right(), button.bottom(), Theme.SELECTION);
            }
        }
        Area minimize = minimizeButton();
        graphics.fill(minimize.x() + 2, minimize.y() + 7, minimize.x() + 9, minimize.y() + 9, Theme.TEXT);
        Area maximize = maximizeButton();
        graphics.outline(maximize.x() + 2, maximize.y() + 2, 7, 7, Theme.TEXT);
        Area close = closeButton();
        graphics.fill(close.x(), close.y(), close.right(), close.bottom(), close.contains(mouseX, mouseY) ? Theme.BAD : 0x40000000);
        for (int i = 0; i < 5; i++) {
            graphics.fill(close.x() + 3 + i, close.y() + 3 + i, close.x() + 4 + i, close.y() + 4 + i, Theme.TEXT);
            graphics.fill(close.x() + 7 - i, close.y() + 3 + i, close.x() + 8 - i, close.y() + 4 + i, Theme.TEXT);
        }

        Area content = content();
        graphics.enableScissor(content.x(), content.y(), content.right(), content.bottom());
        drawContent(graphics, content, mouseX, mouseY, focused);
        graphics.disableScissor();
        if (!maximized) {
            // The grip that shows that the window can be resized
            for (int i = 0; i < 3; i++) {
                graphics.fill(frame.right() - 3 - i * 2, frame.bottom() - 3, frame.right() - 2 - i * 2, frame.bottom() - 2, Theme.MUTED);
                graphics.fill(frame.right() - 3, frame.bottom() - 3 - i * 2, frame.right() - 2, frame.bottom() - 2 - i * 2, Theme.MUTED);
            }
        }
    }

    abstract void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused);

    void click(Area content, double x, double y, boolean doubleClick) {
    }

    /** The mouse moves with the button pressed after a {@link #click}. */
    void drag(Area content, double x, double y) {
    }

    void key(KeyEvent event) {
    }

    void type(String text) {
    }

    /** Positive to go down. */
    void scroll(int lines) {
    }

    void receive(ComputerReply reply) {
    }

    /** What to remember until the screen is opened again. */
    @Nullable Object save() {
        return null;
    }

    void restore(Object state) {
    }
}
