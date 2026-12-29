package com.github.uocraftteam.uocraft.client.os;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Editable text with a cursor and a selection, of one line (fields, the command line) or many (the editor),
 * with the usual shortcuts and a bounded undo history.
 */
final class TextBuffer {
    private static final int UNDO_STEPS = 60;

    private record Snapshot(String text, int cursor) {
    }

    private enum Edit { NONE, TYPING, ERASING, OTHER }

    private final StringBuilder text = new StringBuilder();
    private final int limit;
    private final boolean lines;
    private int cursor;
    /** The other end of the selection; equal to the cursor without one. */
    private int anchor;
    private int firstRow;
    private int firstColumn;
    /** Area drawn last, to place the cursor with the mouse. */
    private int left;
    private int top;
    /** Set when the cursor moves, so that the view follows it once and can then be scrolled away. */
    private boolean follow = true;
    private final Deque<Snapshot> undo = new ArrayDeque<>();
    private final Deque<Snapshot> redo = new ArrayDeque<>();
    /** Consecutive typing is undone in one step. */
    private Edit last = Edit.NONE;
    boolean changed;
    /** Long lines go on below instead of scrolling sideways. */
    boolean wrap;
    /** Characters that fitted across when drawn last. */
    private int columns = Integer.MAX_VALUE;

    TextBuffer(int limit, boolean lines) {
        this.limit = limit;
        this.lines = lines;
    }

    String get() {
        return text.toString();
    }

    int cursor() {
        return cursor;
    }

    String selection() {
        return text.substring(Math.min(cursor, anchor), Math.max(cursor, anchor));
    }

    /** Replaces everything and forgets the history. */
    void set(String value) {
        text.setLength(0);
        text.append(value, 0, Math.min(value.length(), limit));
        cursor = anchor = text.length();
        firstRow = firstColumn = 0;
        follow = true;
        changed = false;
        undo.clear();
        redo.clear();
        last = Edit.NONE;
    }

    /** Replaces the text keeping the cursor where it was. */
    void reload(String value) {
        int at = cursor;
        set(value);
        cursor = anchor = Math.min(at, text.length());
    }

    private void remember(Edit edit) {
        if (edit != last || edit == Edit.OTHER) {
            undo.push(new Snapshot(text.toString(), cursor));
            if (undo.size() > UNDO_STEPS) {
                undo.removeLast();
            }
        }
        redo.clear();
        last = edit;
        changed = follow = true;
    }

    private void restore(Deque<Snapshot> from, Deque<Snapshot> to) {
        if (from.isEmpty()) {
            return;
        }
        to.push(new Snapshot(text.toString(), cursor));
        Snapshot snapshot = from.pop();
        text.setLength(0);
        text.append(snapshot.text);
        cursor = anchor = Math.min(snapshot.cursor, text.length());
        changed = follow = true;
        last = Edit.NONE;
    }

    private boolean deleteSelection() {
        if (cursor == anchor) {
            return false;
        }
        int from = Math.min(cursor, anchor);
        text.delete(from, Math.max(cursor, anchor));
        cursor = anchor = from;
        return true;
    }

    void type(int codepoint) {
        if (codepoint >= 32 && codepoint != 127 && codepoint != '§') {
            insert(Character.toString(codepoint), codepoint == ' ' ? Edit.OTHER : Edit.TYPING);
        }
    }

    void insert(String added) {
        insert(added, Edit.OTHER);
    }

    private void insert(String added, Edit edit) {
        String clean = added.replace("\r", "").replace("\t", "    ").replace("§", "");
        if (!lines) {
            clean = clean.replace('\n', ' ');
        }
        int room = limit - text.length() + selection().length();
        clean = clean.substring(0, Math.max(0, Math.min(clean.length(), room)));
        if (!clean.isEmpty()) {
            remember(cursor == anchor ? edit : Edit.OTHER);
            deleteSelection();
            text.insert(cursor, clean);
            cursor += clean.length();
            anchor = cursor;
        }
    }

    private void erase(int from, int to) {
        if (cursor != anchor) {
            remember(Edit.OTHER);
            deleteSelection();
        } else if (from >= 0 && to <= text.length() && from < to) {
            remember(Edit.ERASING);
            text.delete(from, to);
            cursor = anchor = from;
        }
    }

    private void move(int to, boolean selecting) {
        cursor = Math.max(0, Math.min(text.length(), to));
        if (!selecting) {
            anchor = cursor;
        }
        follow = true;
        last = Edit.NONE;
    }

    private int lineStart(int at) {
        return text.lastIndexOf("\n", at - 1) + 1;
    }

    private int lineEnd(int at) {
        int end = text.indexOf("\n", at);
        return end < 0 ? text.length() : end;
    }

    /** Start and end of every row on screen. */
    private List<int[]> rows() {
        List<int[]> rows = new ArrayList<>();
        for (int start = 0; start <= text.length(); start = lineEnd(start) + 1) {
            int from = start;
            int end = lineEnd(start);
            while (wrap && end - from > columns) {
                int space = text.lastIndexOf(" ", from + columns - 1);
                int cut = space >= from ? space + 1 : from + columns;
                rows.add(new int[]{from, cut});
                from = cut;
            }
            rows.add(new int[]{from, end});
        }
        return rows;
    }

    private static int rowOf(List<int[]> rows, int at) {
        int row = 0;
        while (row + 1 < rows.size() && rows.get(row + 1)[0] <= at) {
            row++;
        }
        return row;
    }

    /** The position at a column of a row, staying in it even when the next one goes on with the same line. */
    private int inRow(List<int[]> rows, int row, int column) {
        int[] bounds = rows.get(row);
        boolean goesOn = row + 1 < rows.size() && rows.get(row + 1)[0] == bounds[1];
        return Math.min(bounds[0] + column, goesOn ? bounds[1] - 1 : bounds[1]);
    }

    boolean key(KeyEvent event) {
        boolean shift = event.hasShiftDown();
        if (event.hasControlDown() && !event.hasAltDown()) {
            switch (event.shortcutKey()) {
                case 'a' -> {
                    anchor = 0;
                    cursor = text.length();
                }
                case 'c', 'x' -> {
                    if (cursor != anchor) {
                        Minecraft.getInstance().keyboardHandler.setClipboard(selection());
                        if (event.shortcutKey() == 'x') {
                            erase(cursor, cursor);
                        }
                    }
                }
                case 'v' -> insert(Minecraft.getInstance().keyboardHandler.getClipboard());
                case 'z' -> restore(shift ? redo : undo, shift ? undo : redo);
                case 'y' -> restore(redo, undo);
                default -> {
                    return false;
                }
            }
            return true;
        }
        switch (event.key()) {
            case InputConstants.KEY_BACKSPACE -> erase(cursor - 1, cursor);
            case InputConstants.KEY_DELETE -> erase(cursor, cursor + 1);
            case InputConstants.KEY_LEFT -> move(cursor - 1, shift);
            case InputConstants.KEY_RIGHT -> move(cursor + 1, shift);
            case InputConstants.KEY_HOME -> move(lineStart(cursor), shift);
            case InputConstants.KEY_END -> move(lineEnd(cursor), shift);
            case InputConstants.KEY_UP, InputConstants.KEY_DOWN -> {
                if (!lines) {
                    return false;
                }
                List<int[]> rows = rows();
                int row = rowOf(rows, cursor);
                int next = row + (event.key() == InputConstants.KEY_UP ? -1 : 1);
                if (next >= 0 && next < rows.size()) {
                    move(inRow(rows, next, cursor - rows.get(row)[0]), shift);
                }
            }
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
                if (!lines) {
                    return false;
                }
                insert("\n");
            }
            case InputConstants.KEY_TAB -> {
                if (!lines) {
                    return false;
                }
                insert("    ");
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    void scroll(int amount) {
        firstRow = Math.max(0, Math.min(rows().size() - 1, firstRow + amount));
    }

    private int at(double x, double y) {
        List<int[]> rows = rows();
        int row = firstRow + Math.max(0, (int) Math.floor((y - top) / Draw.ROW));
        int column = firstColumn + Math.max(0, (int) Math.round((x - left) / Draw.CELL));
        return inRow(rows, Math.min(row, rows.size() - 1), column);
    }

    void click(double x, double y, boolean selecting) {
        move(at(x, y), selecting);
    }

    void drag(double x, double y) {
        move(at(x, y), true);
    }

    void render(GuiGraphicsExtractor g, Font font, int x, int y, int width, int height, boolean focused, int color) {
        left = x;
        top = y;
        columns = Math.max(1, width / Draw.CELL);
        int visible = Math.max(1, height / Draw.ROW);
        List<int[]> rows = rows();
        int row = rowOf(rows, cursor);
        int column = cursor - rows.get(row)[0];
        if (follow) {
            firstRow = Math.max(Math.min(firstRow, row), row - visible + 1);
            firstColumn = wrap ? 0 : Math.max(Math.min(firstColumn, column), column - columns + 1);
            follow = false;
        }
        int from = Math.min(cursor, anchor);
        int to = Math.max(cursor, anchor);
        for (int i = firstRow; i < Math.min(rows.size(), firstRow + visible); i++) {
            int start = rows.get(i)[0];
            int end = rows.get(i)[1];
            int lineY = y + (i - firstRow) * Draw.ROW;
            // The selection, one extra cell marking a selected line break
            boolean breaks = end < text.length() && text.charAt(end) == '\n';
            int a = Math.max(from - start, firstColumn);
            int b = Math.min(to - start, Math.min(end - start + (breaks ? 1 : 0), firstColumn + columns));
            if (a < b) {
                g.fill(x + (a - firstColumn) * Draw.CELL, lineY, x + (b - firstColumn) * Draw.CELL,
                        lineY + Draw.ROW, Draw.SELECTION);
            }
            if (end - start > firstColumn) {
                Draw.mono(g, font, text.substring(start + firstColumn, Math.min(end, start + firstColumn + columns)),
                        x, lineY + 1, color);
            }
        }
        if (focused && System.currentTimeMillis() / 500 % 2 == 0 && row >= firstRow && row < firstRow + visible
                && column >= firstColumn) {
            int cx = x + (column - firstColumn) * Draw.CELL;
            int cy = y + (row - firstRow) * Draw.ROW;
            g.fill(cx, cy, cx + 1, cy + Draw.ROW, Draw.ACCENT);
        }
    }
}
