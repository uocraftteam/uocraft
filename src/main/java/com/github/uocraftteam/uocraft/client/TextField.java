package com.github.uocraftteam.uocraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Util;
import com.mojang.blaze3d.platform.InputConstants;

/** One line of text being written. */
final class TextField {
    private final int maxLength;
    private String value = "";
    private int cursor;

    TextField(int maxLength) {
        this.maxLength = maxLength;
    }

    String value() {
        return value;
    }

    String beforeCursor() {
        return value.substring(0, cursor);
    }

    void replaceBeforeCursor(String text) {
        String after = value.substring(cursor);
        set(text + after);
        cursor = Math.min(text.length(), value.length());
    }

    void set(String text) {
        value = text.length() > maxLength ? text.substring(0, maxLength) : text;
        cursor = value.length();
    }

    void type(String text) {
        StringBuilder allowed = new StringBuilder();
        text.chars().filter(c -> c >= ' ' && c != 127 && c != '§').forEach(c -> allowed.append((char) c));
        int room = maxLength - value.length();
        String added = allowed.length() > room ? allowed.substring(0, Math.max(0, room)) : allowed.toString();
        value = value.substring(0, cursor) + added + value.substring(cursor);
        cursor += added.length();
    }

    boolean key(KeyEvent event) {
        boolean control = event.hasControlDown() && !event.hasAltDown();
        if (control && event.shortcutKey() == 'v') {
            type(Minecraft.getInstance().keyboardHandler.getClipboard().lines().findFirst().orElse(""));
        } else if (event.key() == InputConstants.KEY_BACKSPACE) {
            if (cursor > 0) {
                value = value.substring(0, cursor - 1) + value.substring(cursor);
                cursor--;
            }
        } else if (event.key() == InputConstants.KEY_DELETE) {
            if (cursor < value.length()) {
                value = value.substring(0, cursor) + value.substring(cursor + 1);
            }
        } else if (event.isLeft()) {
            cursor = Math.max(0, cursor - 1);
        } else if (event.isRight()) {
            cursor = Math.min(value.length(), cursor + 1);
        } else if (event.key() == InputConstants.KEY_HOME || control && event.shortcutKey() == 'a') {
            cursor = 0;
        } else if (event.key() == InputConstants.KEY_END || control && event.shortcutKey() == 'e') {
            cursor = value.length();
        } else {
            return false;
        }
        return true;
    }

    /** Draws the text after a prompt, scrolled so that the cursor is always visible. */
    void draw(GuiGraphicsExtractor graphics, Font font, String prompt, int x, int y, int width, boolean focused) {
        String shownPrompt = prompt;
        while (!shownPrompt.isEmpty() && font.width(shownPrompt) > width / 2) {
            shownPrompt = shownPrompt.substring(1);
        }
        Theme.text(graphics, font, shownPrompt, x, y, Theme.ACCENT);
        int start = x + font.width(shownPrompt);
        int room = width - font.width(shownPrompt) - 3;
        int from = 0;
        while (from < cursor && font.width(value.substring(from, cursor)) > room) {
            from++;
        }
        String visible = font.plainSubstrByWidth(value.substring(from), Math.max(0, room));
        Theme.text(graphics, font, visible, start, y, Theme.TEXT);
        if (focused && Util.getMillis() / 500 % 2 == 0) {
            int at = start + font.width(value.substring(from, cursor));
            graphics.fill(at, y - 1, at + 1, y + 9, Theme.TEXT);
        }
    }

    /** The same as {@link #draw} with all characters of the same width, for the terminal. */
    void drawMonospaced(GuiGraphicsExtractor graphics, Font font, String prompt, int x, int y, int width, boolean focused) {
        int columns = Math.max(8, width / Theme.CELL);
        String shownPrompt = prompt.length() > columns / 2 ? prompt.substring(prompt.length() - columns / 2) : prompt;
        int room = columns - shownPrompt.length() - 1;
        int from = Math.max(0, cursor - room);
        Theme.monospaced(graphics, font, shownPrompt, x, y, Theme.ACCENT);
        int start = x + shownPrompt.length() * Theme.CELL;
        Theme.monospaced(graphics, font, value.substring(from, Math.min(value.length(), from + room)), start, y, Theme.TEXT);
        if (focused && Util.getMillis() / 500 % 2 == 0) {
            int at = start + (cursor - from) * Theme.CELL;
            graphics.fill(at, y - 1, at + 1, y + 9, Theme.TEXT);
        }
    }
}
