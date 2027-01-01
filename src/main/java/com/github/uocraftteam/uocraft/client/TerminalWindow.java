package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.ComputerState;
import com.github.uocraftteam.uocraft.computer.Limits;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;

/** A terminal. Its screen comes from the server; the line being typed stays here until Enter. */
final class TerminalWindow extends OsWindow {
    final int id;
    private final TextField input = new TextField(Limits.MAX_LINE);
    /** Lines scrolled up from the bottom. */
    private int scrolled;
    /** Position in the history while going through it with the arrows, or -1. */
    private int recalled = -1;

    TerminalWindow(OsScreen os, int id) {
        super(os, Icon.TERMINAL, "terminal", 336, 160);
        this.id = id;
    }

    private String screen() {
        return os.state().terminals().stream().filter(terminal -> terminal.id() == id)
                .map(ComputerState.Term::screen).findFirst().orElse("");
    }

    private void send(ComputerRequest.Op op, String data) {
        send(op, Integer.toString(id), data);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        graphics.fill(content.x(), content.y(), content.right(), content.bottom(), 0xFF0D1014);
        int columns = Math.max(8, (content.width() - 8) / Theme.CELL);
        int visible = Math.max(1, (content.height() - 4) / LINE);
        String screen = screen();
        String all = screen + input.value();
        int cursor = screen.length() + input.cursor();

        List<String> rows = new ArrayList<>();
        int cursorRow = 0;
        int cursorColumn = 0;
        int start = 0;
        for (String line : all.split("\n", -1)) {
            int end = start + line.length();
            int from = start;
            do { // Long lines go on in the next row
                int to = Math.min(end, from + columns);
                if (cursor >= from && (cursor < to || cursor == end && to == end)) {
                    cursorRow = rows.size();
                    cursorColumn = cursor - from;
                }
                rows.add(all.substring(from, to));
                from = to;
            } while (from < end);
            start = end + 1;
        }

        scrolled = Math.clamp(scrolled, 0, Math.max(0, rows.size() - visible));
        int first = Math.max(0, rows.size() - visible - scrolled);
        for (int i = first; i < Math.min(rows.size(), first + visible); i++) {
            Theme.monospaced(graphics, font, rows.get(i), content.x() + 3, content.y() + 3 + (i - first) * LINE, Theme.TEXT);
        }
        if (focused && cursorRow >= first && cursorRow < first + visible && Util.getMillis() / 500 % 2 == 0) {
            int x = content.x() + 3 + cursorColumn * Theme.CELL;
            int y = content.y() + 2 + (cursorRow - first) * LINE;
            graphics.fill(x, y, x + 1, y + LINE, Theme.ACCENT);
        }
        Theme.scrollbar(graphics, content, rows.size(), visible, first);
    }

    private void enter() {
        send(ComputerRequest.Op.INPUT, input.value());
        input.set("");
        recalled = -1;
        scrolled = 0;
    }

    private void recall(int direction) {
        List<String> history = os.state().history();
        int position = Math.clamp((recalled < 0 ? history.size() : recalled) + direction, 0, history.size());
        recalled = position == history.size() ? -1 : position;
        input.set(recalled < 0 ? "" : history.get(recalled));
        scrolled = 0;
    }

    @Override
    void key(KeyEvent event) {
        if (event.isPaste()) {
            // Every complete line is entered, a few at most
            String[] lines = Minecraft.getInstance().keyboardHandler.getClipboard().replace("\r", "").split("\n", -1);
            for (int i = 0; i < Math.min(lines.length, Limits.MAX_PENDING_INPUT); i++) {
                input.type(lines[i]);
                if (i < lines.length - 1) {
                    enter();
                }
            }
        } else if (event.hasControlDown() && event.shortcutKey() == 'c') {
            send(ComputerRequest.Op.INTERRUPT, "");
            input.set("");
        } else if (event.hasControlDown() && event.shortcutKey() == 'd') {
            if (input.value().isEmpty()) {
                send(ComputerRequest.Op.END_INPUT, "");
            }
        } else if (event.hasControlDown() && event.shortcutKey() == 'u') {
            input.set("");
        } else if (event.isConfirmation()) {
            enter();
        } else if (event.isUp()) {
            recall(-1);
        } else if (event.isDown()) {
            recall(1);
        } else if (event.key() == InputConstants.KEY_PAGEUP) {
            scrolled += 5;
        } else if (event.key() == InputConstants.KEY_PAGEDOWN) {
            scrolled -= 5;
        } else if (input.key(event)) {
            scrolled = 0;
        }
    }

    @Override
    void type(String text) {
        input.type(text);
        scrolled = 0;
    }

    @Override
    void scroll(int lines) {
        scrolled -= lines;
    }

    @Override
    void closed() {
        send(ComputerRequest.Op.CLOSE_TERMINAL, "");
    }
}
