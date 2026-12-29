package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.os.OsLimits;
import com.github.uocraftteam.uocraft.os.OsRequestPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.List;

final class TerminalWindow extends OsWindow {
    private static final int SCROLLBACK = 500;
    private static final int HISTORY = 50;

    /** {@code continued} marks a row that is the rest of the line above. */
    private record Line(String text, int color, boolean continued) {
    }

    /** A place in the wrapped text. */
    private record Point(int row, int column) {
        boolean before(Point other) {
            return row < other.row || row == other.row && column < other.column;
        }
    }

    private final List<Line> lines = new ArrayList<>();
    private final List<String> history = new ArrayList<>();
    private final TextBuffer input = new TextBuffer(OsLimits.MAX_COMMAND, false);
    private int historyAt;
    /** Rows scrolled up from the bottom. */
    private int up;
    /** What was drawn last, to select with the mouse. */
    private List<Line> shown = List.of();
    private int firstShown;
    private int originX;
    private int originY;
    private int columns = 1;
    private Point from;
    private Point to;

    TerminalWindow(OsScreen os) {
        super(os, "terminal", 60, 8, 318, 176, 160, 90);
    }

    private String prompt() {
        return os.user + "@" + os.host + ":" + os.shortPath(os.cwd) + "$ ";
    }

    void print(String text, int color) {
        text.lines().forEach(line -> lines.add(new Line(line.replace("\t", "    "), color, false)));
        from = to = null;
        if (lines.size() > SCROLLBACK) {
            lines.subList(0, lines.size() - SCROLLBACK).clear();
        }
    }

    void clear() {
        lines.clear();
        up = 0;
        from = to = null;
    }

    @Override
    void reset() {
        clear();
        input.set("");
        history.clear();
        historyAt = 0;
    }

    @Override
    void content(int x, int y, int w, int h, boolean focused) {
        g.fill(x, y, x + w, y + h, Draw.DEEP);
        int fitting = Math.max(8, (w - 8) / Draw.CELL);
        if (fitting != columns) {
            columns = fitting;
            from = to = null; // The rows are cut elsewhere now
        }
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
            wrapped.add(new Line("", Draw.INK, true));
        }
        up = Math.max(0, Math.min(up, wrapped.size() - rows));
        int first = Math.max(0, wrapped.size() - rows - up);
        shown = wrapped;
        firstShown = first;
        originX = x + 3;
        originY = y + 2;
        area(x, y, w, h, () -> { });
        for (int i = first; i < Math.min(wrapped.size(), first + rows); i++) {
            Line line = wrapped.get(i);
            highlight(i, line, y + 1 + (i - first) * Draw.ROW);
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
            into.add(new Line(text.substring(i, Math.min(text.length(), i + columns)), color, i > 0));
        }
    }

    private boolean selected() {
        return from != null && !from.equals(to);
    }

    private void highlight(int row, Line line, int y) {
        if (!selected()) {
            return;
        }
        Point start = from.before(to) ? from : to;
        Point end = from.before(to) ? to : from;
        if (row < start.row || row > end.row) {
            return;
        }
        int a = row == start.row ? start.column : 0;
        int b = row == end.row ? end.column : Math.max(1, line.text().length());
        if (a < b) {
            g.fill(originX + a * Draw.CELL, y, originX + b * Draw.CELL, y + Draw.ROW, Draw.SELECTION);
        }
    }

    private Point point(double px, double py) {
        int row = firstShown + (int) Math.floor((py - originY) / Draw.ROW);
        row = Math.max(0, Math.min(shown.size() - 1, row));
        int column = (int) Math.round((px - originX) / Draw.CELL);
        return new Point(row, Math.max(0, Math.min(column, shown.get(row).text().length())));
    }

    String selectedText() {
        if (!selected()) {
            return "";
        }
        Point start = from.before(to) ? from : to;
        Point end = from.before(to) ? to : from;
        StringBuilder text = new StringBuilder();
        for (int row = start.row; row <= Math.min(end.row, shown.size() - 1); row++) {
            String line = shown.get(row).text();
            if (row > start.row && !shown.get(row).continued()) {
                text.append('\n');
            }
            int a = row == start.row ? Math.min(start.column, line.length()) : 0;
            int b = row == end.row ? Math.min(end.column, line.length()) : line.length();
            text.append(line, a, Math.max(a, b));
        }
        return text.toString();
    }

    @Override
    void click(MouseButtonEvent event, boolean doubleClick) {
        if (shown.isEmpty()) {
            return;
        }
        from = point(event.x(), event.y());
        to = from;
    }

    @Override
    void drag(double px, double py) {
        if (from != null && !shown.isEmpty()) {
            // Dragging past an edge scrolls
            up = py < originY ? up + 1 : py > y + height ? Math.max(0, up - 1) : up;
            to = point(px, py);
        }
    }

    /** The answer to Tab, if the line is still the one it was asked for. */
    void completed(String asked, String data) {
        if (!input.get().substring(0, input.cursor()).equals(asked)) {
            return;
        }
        List<String> parts = List.of(data.split("\n", -1));
        String addition = parts.getFirst();
        if (!addition.isEmpty()) {
            input.insert(addition);
        } else {
            List<String> choices = parts.subList(1, parts.size()).stream().filter(c -> !c.isEmpty()).toList();
            if (!choices.isEmpty()) {
                print(prompt() + input.get(), Draw.INK);
                print(String.join("  ", choices), Draw.DIM);
            }
        }
    }

    @Override
    boolean key(KeyEvent event) {
        up = event.key() == InputConstants.KEY_PAGEUP || event.key() == InputConstants.KEY_PAGEDOWN ? up : 0;
        Keyboard keyboard = new Keyboard();
        if (event.hasControlDown() && !event.hasAltDown()) {
            switch (event.shortcutKey()) {
                case 'l' -> clear();
                case 'c' -> {
                    if (event.hasShiftDown()) {
                        keyboard.copy(selected() ? selectedText() : input.selection());
                    } else {
                        print(prompt() + input.get() + "^C", Draw.INK);
                        input.set("");
                        historyAt = history.size();
                    }
                }
                case 'a' -> input.key(keyboard.press(InputConstants.KEY_HOME, event));
                case 'e' -> input.key(keyboard.press(InputConstants.KEY_END, event));
                default -> {
                    return input.key(event);
                }
            }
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
            case InputConstants.KEY_TAB ->
                    os.send(OsRequestPayload.COMPLETE, "", input.get().substring(0, input.cursor()), 0);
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

    /** Helpers for the shortcuts that stand for other keys. */
    private static final class Keyboard {
        void copy(String text) {
            if (!text.isEmpty()) {
                Minecraft.getInstance().keyboardHandler.setClipboard(text);
            }
        }

        KeyEvent press(int key, KeyEvent event) {
            return new KeyEvent(key, 0, event.modifiers() & InputConstants.MOD_SHIFT, false);
        }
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
