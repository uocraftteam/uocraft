package com.github.uocraftteam.uocraft.client.os;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;

/** Editable text with a cursor, of one line (fields, the command line) or many (the editor). */
final class TextBuffer {
    private final StringBuilder text = new StringBuilder();
    private final int limit;
    private final boolean lines;
    private int cursor;
    private int firstRow;
    private int firstColumn;
    /** Area drawn last, to place the cursor with the mouse. */
    private int left;
    private int top;
    /** Set when the cursor moves, so that the view follows it once and can then be scrolled away. */
    private boolean follow = true;
    boolean changed;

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

    void set(String value) {
        text.setLength(0);
        text.append(value, 0, Math.min(value.length(), limit));
        cursor = text.length();
        follow = true;
        changed = false;
    }

    /** Replaces the text keeping the cursor where it was. */
    void reload(String value) {
        int at = cursor;
        set(value);
        cursor = Math.min(at, text.length());
    }

    void type(int codepoint) {
        if (codepoint >= 32 && codepoint != 127 && codepoint != '§') {
            insert(Character.toString(codepoint));
        }
    }

    private void insert(String added) {
        String clean = added.replace("\r", "").replace("\t", "    ").replace("§", "");
        if (!lines) {
            clean = clean.replace('\n', ' ');
        }
        clean = clean.substring(0, Math.max(0, Math.min(clean.length(), limit - text.length())));
        if (!clean.isEmpty()) {
            text.insert(cursor, clean);
            cursor += clean.length();
            changed = follow = true;
        }
    }

    private int lineStart(int at) {
        return text.lastIndexOf("\n", at - 1) + 1;
    }

    private int lineEnd(int at) {
        int end = text.indexOf("\n", at);
        return end < 0 ? text.length() : end;
    }

    boolean key(KeyEvent event) {
        follow = true;
        if (event.isPaste()) {
            insert(Minecraft.getInstance().keyboardHandler.getClipboard());
            return true;
        }
        switch (event.key()) {
            case InputConstants.KEY_BACKSPACE -> {
                if (cursor > 0) {
                    text.deleteCharAt(--cursor);
                    changed = true;
                }
            }
            case InputConstants.KEY_DELETE -> {
                if (cursor < text.length()) {
                    text.deleteCharAt(cursor);
                    changed = true;
                }
            }
            case InputConstants.KEY_LEFT -> cursor = Math.max(0, cursor - 1);
            case InputConstants.KEY_RIGHT -> cursor = Math.min(text.length(), cursor + 1);
            case InputConstants.KEY_HOME -> cursor = lineStart(cursor);
            case InputConstants.KEY_END -> cursor = lineEnd(cursor);
            case InputConstants.KEY_UP, InputConstants.KEY_DOWN -> {
                if (!lines) {
                    return false;
                }
                int start = lineStart(cursor);
                int column = cursor - start;
                if (event.key() == InputConstants.KEY_UP && start > 0) {
                    int previous = lineStart(start - 1);
                    cursor = Math.min(previous + column, start - 1);
                } else if (event.key() == InputConstants.KEY_DOWN && lineEnd(cursor) < text.length()) {
                    int next = lineEnd(cursor) + 1;
                    cursor = Math.min(next + column, lineEnd(next));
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

    void scroll(int rows) {
        int total = (int) text.chars().filter(c -> c == '\n').count() + 1;
        firstRow = Math.max(0, Math.min(total - 1, firstRow + rows));
    }

    void click(double x, double y) {
        int row = firstRow + Math.max(0, (int) (y - top) / Draw.ROW);
        int column = firstColumn + Math.max(0, (int) Math.round((x - left) / Draw.CELL));
        int at = 0;
        for (int i = 0; i < row && lineEnd(at) < text.length(); i++) {
            at = lineEnd(at) + 1;
        }
        cursor = Math.min(at + column, lineEnd(at));
        follow = true;
    }

    void render(GuiGraphicsExtractor g, Font font, int x, int y, int width, int height, boolean focused, int color) {
        left = x;
        top = y;
        int columns = Math.max(1, width / Draw.CELL);
        int rows = Math.max(1, height / Draw.ROW);
        int row = (int) text.substring(0, cursor).chars().filter(c -> c == '\n').count();
        int column = cursor - lineStart(cursor);
        if (follow) {
            firstRow = Math.max(Math.min(firstRow, row), row - rows + 1);
            firstColumn = Math.max(Math.min(firstColumn, column), column - columns + 1);
            follow = false;
        }
        String[] all = text.toString().split("\n", -1);
        for (int i = firstRow; i < Math.min(all.length, firstRow + rows); i++) {
            String line = all[i];
            if (line.length() > firstColumn) {
                Draw.mono(g, font, line.substring(firstColumn, Math.min(line.length(), firstColumn + columns)),
                        x, y + (i - firstRow) * Draw.ROW + 1, color);
            }
        }
        if (focused && System.currentTimeMillis() / 500 % 2 == 0 && row >= firstRow && row < firstRow + rows
                && column >= firstColumn) {
            int cx = x + (column - firstColumn) * Draw.CELL;
            int cy = y + (row - firstRow) * Draw.ROW;
            g.fill(cx, cy, cx + 1, cy + Draw.ROW, Draw.ACCENT);
        }
    }
}
