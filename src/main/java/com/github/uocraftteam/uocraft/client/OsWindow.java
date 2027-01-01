package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** A window of the desktop: the frame is the same for all, each program fills the inside. */
abstract sealed class OsWindow permits TerminalWindow, FilesWindow, EditorWindow, BrowserWindow,
        NetworkWindow, MessagesWindow, ProcessesWindow, ServerWindow {
    static final int TITLE_BAR = 12;
    static final int LINE = 10;

    final OsScreen os;
    final Font font;
    final Icon icon;
    private final String name;
    /** Where it is when not maximized. */
    Area bounds;
    boolean maximized;

    OsWindow(OsScreen os, Icon icon, String name, int width, int height) {
        this.os = os;
        this.font = os.getFont();
        this.icon = icon;
        this.name = name;
        this.bounds = new Area(0, 0, width, height);
    }

    String title() {
        return Component.translatable("gui.uocraft.os." + name).getString();
    }

    static String translate(String key, Object... arguments) {
        return Component.translatable("gui.uocraft.os." + key, arguments).getString();
    }

    void send(ComputerRequest.Op op, String argument, String data) {
        os.send(op, argument, data);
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

    final void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean focused) {
        Area frame = frame();
        graphics.fill(frame.x() + 2, frame.y() + 2, frame.right() + 2, frame.bottom() + 2, 0x60000000);
        graphics.fill(frame.x(), frame.y(), frame.right(), frame.bottom(), Theme.WINDOW);
        graphics.fill(frame.x(), frame.y(), frame.right(), frame.y() + TITLE_BAR + 1, focused ? Theme.TITLE_FOCUSED : Theme.TITLE);
        graphics.outline(frame.x(), frame.y(), frame.width(), frame.height(), focused ? Theme.BORDER_FOCUSED : Theme.BORDER);
        icon.draw(graphics, frame.x() + 2, frame.y() + 1);
        Theme.text(graphics, font, Theme.fit(font, title(), frame.width() - 44), frame.x() + 17, frame.y() + 3, Theme.TEXT);

        Area maximize = maximizeButton();
        if (maximize.contains(mouseX, mouseY)) {
            graphics.fill(maximize.x(), maximize.y(), maximize.right(), maximize.bottom(), Theme.SELECTION);
        }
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
    }

    abstract void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused);

    void click(Area content, double x, double y, boolean doubleClick) {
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

    /** @return false to stay open, after telling why */
    boolean mayClose() {
        return true;
    }

    /** The player closed it. */
    void closed() {
    }
}
