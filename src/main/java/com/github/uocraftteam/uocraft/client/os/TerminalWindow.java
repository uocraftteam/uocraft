package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.os.OsLimits;
import com.github.uocraftteam.uocraft.os.OsRequestPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

import java.util.ArrayList;
import java.util.List;

final class TerminalWindow extends OsWindow {
    private static final int SCROLLBACK = 500;
    private static final int HISTORY = 50;

    private record Line(String text, int color) {
    }

    private final List<Line> lines = new ArrayList<>();
    private final List<String> history = new ArrayList<>();
    private final TextBuffer input = new TextBuffer(OsLimits.MAX_COMMAND, false);
    private int historyAt;
    /** Rows scrolled up from the bottom. */
    private int up;

    TerminalWindow(OsScreen os) {
        super(os, "terminal", 54, 8, 306, 176);
    }

    private String prompt() {
        return os.user + "@" + os.host + ":" + os.shortPath(os.cwd) + "$ ";
    }

    void print(String text, int color) {
        text.lines().forEach(line -> lines.add(new Line(line.replace("\t", "    "), color)));
        if (lines.size() > SCROLLBACK) {
            lines.subList(0, lines.size() - SCROLLBACK).clear();
        }
    }

    void clear() {
        lines.clear();
        up = 0;
    }

    @Override
    void reset() {
        clear();
        input.set("");
    }

    @Override
    void content(int x, int y, int w, int h, boolean focused) {
        g.fill(x, y, x + w, y + h, Draw.DEEP);
        int columns = Math.max(8, (w - 8) / Draw.CELL);
        int rows = Math.max(1, (h - 2) / Draw.ROW);
        List<Line> wrapped = new ArrayList<>();
        for (Line line : lines) {
            wrap(wrapped, line.text(), line.color(), columns);
        }
        String command = prompt() + input.get();
        int cursor = prompt().length() + input.cursor();
        int commandStart = wrapped.size();
        wrap(wrapped, command, Draw.INK, columns);
        if (cursor / columns >= wrapped.size() - commandStart) {
            wrapped.add(new Line("", Draw.INK));
        }
        up = Math.max(0, Math.min(up, wrapped.size() - rows));
        int first = Math.max(0, wrapped.size() - rows - up);
        for (int i = first; i < Math.min(wrapped.size(), first + rows); i++) {
            Line line = wrapped.get(i);
            Draw.mono(g, font, line.text(), x + 3, y + 2 + (i - first) * Draw.ROW, line.color());
        }
        // The prompt in the accent colour, over what was drawn
        if (commandStart >= first && commandStart < first + rows) {
            String start = prompt().substring(0, Math.min(prompt().length(), columns));
            Draw.mono(g, font, start, x + 3, y + 2 + (commandStart - first) * Draw.ROW, Draw.ACCENT);
        }
        int row = commandStart + cursor / columns - first;
        if (focused && System.currentTimeMillis() / 500 % 2 == 0 && row >= 0 && row < rows) {
            int cx = x + 3 + cursor % columns * Draw.CELL;
            int cy = y + 1 + row * Draw.ROW;
            g.fill(cx, cy, cx + 1, cy + Draw.ROW, Draw.ACCENT);
        }
        Draw.scrollbar(g, x + w - 3, y + 1, h - 2, wrapped.size(), rows, first);
    }

    private static void wrap(List<Line> into, String text, int color, int columns) {
        for (int i = 0; i == 0 || i < text.length(); i += columns) {
            into.add(new Line(text.substring(i, Math.min(text.length(), i + columns)), color));
        }
    }

    @Override
    boolean key(KeyEvent event) {
        up = event.key() == InputConstants.KEY_PAGEUP || event.key() == InputConstants.KEY_PAGEDOWN ? up : 0;
        if (event.hasControlDown() && event.shortcutKey() == 'l') {
            clear();
            return true;
        }
        if (event.hasControlDown() && event.shortcutKey() == 'c') {
            print(prompt() + input.get() + "^C", Draw.INK);
            input.set("");
            return true;
        }
        switch (event.key()) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
                String command = input.get();
                print(prompt() + command, Draw.INK);
                input.set("");
                if (!command.isBlank()) {
                    if (history.isEmpty() || !history.getLast().equals(command)) {
                        history.add(command);
                        if (history.size() > HISTORY) {
                            history.removeFirst();
                        }
                    }
                    os.send(OsRequestPayload.EXEC, "", command, 0);
                }
                historyAt = history.size();
            }
            case InputConstants.KEY_UP -> recall(historyAt - 1);
            case InputConstants.KEY_DOWN -> recall(historyAt + 1);
            case InputConstants.KEY_PAGEUP -> up += 5;
            case InputConstants.KEY_PAGEDOWN -> up = Math.max(0, up - 5);
            default -> {
                return input.key(event);
            }
        }
        return true;
    }

    private void recall(int at) {
        if (at >= 0 && at <= history.size()) {
            historyAt = at;
            input.set(at == history.size() ? "" : history.get(at));
        }
    }

    @Override
    void type(CharacterEvent event) {
        up = 0;
        input.type(event.codepoint());
    }

    @Override
    void scroll(double px, double py, int rows) {
        up = Math.max(0, up - rows);
    }
}
