package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.network.ComputerActionPayload;
import com.github.uocraftteam.uocraft.network.ComputerStatePayload;
import com.github.uocraftteam.uocraft.os.Limits;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;

/** A terminal: the screen comes from the server; the line being typed stays here until Enter. */
final class TerminalWindow extends Window {
    final int id;
    private final StringBuilder input = new StringBuilder();
    private int cursor;
    /** Lines scrolled up from the bottom. */
    private int scrolled;
    /** Position in the history while going through it with the arrows, or -1. */
    private int recalled = -1;

    TerminalWindow(Desktop desktop, int id) {
        super(desktop, App.TERMINAL, 252, 148);
        this.id = id;
    }

    @Override
    String title() {
        return app.title() + " " + id;
    }

    private String screen() {
        return desktop.state().terminals().stream()
                .filter(term -> term.id() == id)
                .map(ComputerStatePayload.Term::screen)
                .findFirst().orElse("");
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Font font, boolean focused, int mouseX, int mouseY) {
        int left = contentX();
        int top = contentY();
        graphics.fill(left, top, left + contentWidth(), top + contentHeight(), Draw.CONSOLE);

        int columns = Math.max(1, (contentWidth() - 8) / Draw.CELL);
        int rows = Math.max(1, (contentHeight() - 3) / Draw.LINE);
        String screen = screen();
        String all = screen + input;
        int cursorAt = screen.length() + cursor;

        List<String> lines = new ArrayList<>();
        int cursorLine = 0;
        int cursorColumn = 0;
        int start = 0;
        while (true) {
            int end = all.indexOf('\n', start);
            boolean last = end < 0;
            if (last) {
                end = all.length();
            }
            // Long lines go on in the next row
            int from = start;
            do {
                int to = Math.min(end, from + columns);
                if (cursorAt >= from && (cursorAt < to || cursorAt == end && to == end)) {
                    cursorLine = lines.size();
                    cursorColumn = cursorAt - from;
                }
                lines.add(all.substring(from, to));
                from = to;
            } while (from < end);
            if (last) {
                break;
            }
            start = end + 1;
        }

        scrolled = Math.clamp(scrolled, 0, Math.max(0, lines.size() - rows));
        int first = Math.max(0, lines.size() - rows - scrolled);
        for (int i = first; i < Math.min(lines.size(), first + rows); i++) {
            Draw.mono(graphics, font, lines.get(i), left + 3, top + 2 + (i - first) * Draw.LINE, Draw.CONSOLE_TEXT);
        }
        if (focused && cursorLine >= first && cursorLine < first + rows && Util.getMillis() / 500 % 2 == 0) {
            int x = left + 3 + cursorColumn * Draw.CELL;
            int y = top + 2 + (cursorLine - first) * Draw.LINE;
            graphics.fill(x, y + 8, x + Draw.CELL - 1, y + 9, Draw.ACCENT);
        }
        if (lines.size() > rows) {
            int track = contentHeight() - 2;
            int thumb = Math.max(8, track * rows / lines.size());
            int y = top + 1 + (track - thumb) * first / (lines.size() - rows);
            graphics.fill(left + contentWidth() - 3, y, left + contentWidth() - 1, y + thumb, 0x80FFFFFF);
        }
    }

    @Override
    void scroll(double amount) {
        scrolled += (int) Math.signum(amount) * 3;
    }

    private void set(String text) {
        input.setLength(0);
        input.append(text);
        cursor = input.length();
    }

    private void insert(String text) {
        String part = text.substring(0, Math.min(text.length(), Limits.MAX_LINE - 1 - input.length()));
        input.insert(cursor, part);
        cursor += part.length();
        scrolled = 0;
    }

    @Override
    void type(String text) {
        insert(text);
    }

    private void enter() {
        desktop.send(ComputerActionPayload.Action.INPUT, id, input.toString(), "");
        set("");
        recalled = -1;
        scrolled = 0;
    }

    private void recall(int direction) {
        List<String> history = desktop.state().history();
        if (history.isEmpty()) {
            return;
        }
        int position = recalled < 0 ? history.size() : recalled;
        position = Math.clamp(position + direction, 0, history.size());
        recalled = position == history.size() ? -1 : position;
        set(recalled < 0 ? "" : history.get(recalled));
    }

    @Override
    void key(KeyEvent event) {
        if (event.hasControlDown()) {
            switch (event.shortcutKey()) {
                case 'c' -> {
                    desktop.send(ComputerActionPayload.Action.INTERRUPT, id, "", "");
                    set("");
                }
                case 'd' -> {
                    if (input.isEmpty()) {
                        desktop.send(ComputerActionPayload.Action.END_INPUT, id, "", "");
                    }
                }
                case 'u' -> set("");
                case 'v' -> paste();
                default -> {
                }
            }
            return;
        }
        switch (event.key()) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> enter();
            case InputConstants.KEY_BACKSPACE -> {
                if (cursor > 0) {
                    input.deleteCharAt(--cursor);
                }
            }
            case InputConstants.KEY_DELETE -> {
                if (cursor < input.length()) {
                    input.deleteCharAt(cursor);
                }
            }
            case InputConstants.KEY_LEFT -> cursor = Math.max(0, cursor - 1);
            case InputConstants.KEY_RIGHT -> cursor = Math.min(input.length(), cursor + 1);
            case InputConstants.KEY_HOME -> cursor = 0;
            case InputConstants.KEY_END -> cursor = input.length();
            case InputConstants.KEY_UP -> recall(-1);
            case InputConstants.KEY_DOWN -> recall(1);
            case InputConstants.KEY_PAGEUP -> scrolled += 8;
            case InputConstants.KEY_PAGEDOWN -> scrolled -= 8;
            default -> {
            }
        }
    }

    private void paste() {
        String clipboard = Minecraft.getInstance().keyboardHandler.getClipboard().replace("\r", "");
        String[] lines = clipboard.split("\n", -1);
        // Every complete line is entered, a few at most
        for (int i = 0; i < Math.min(lines.length, Limits.MAX_PENDING_INPUT); i++) {
            insert(lines[i]);
            if (i < lines.length - 1) {
                enter();
            }
        }
    }

    @Override
    void closed() {
        desktop.send(ComputerActionPayload.Action.CLOSE_TERMINAL, id, "", "");
    }
}
