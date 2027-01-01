package com.github.uocraftteam.uocraft.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The colors and the few drawing pieces that the whole operating system shares. */
final class Theme {
    static final int DESKTOP_TOP = 0xFF12343B;
    static final int DESKTOP_BOTTOM = 0xFF1D5C63;
    static final int BAR = 0xF0101418;
    static final int WINDOW = 0xFF1E232B;
    static final int PANEL = 0xFF2A313C;
    static final int BORDER = 0xFF0B0E12;
    static final int BORDER_FOCUSED = 0xFF6FC3B2;
    static final int TITLE = 0xFF343B47;
    static final int TITLE_FOCUSED = 0xFF24766C;
    static final int TEXT = 0xFFE4E8EF;
    static final int MUTED = 0xFF8D97A8;
    static final int ACCENT = 0xFF6FC3B2;
    static final int LINK = 0xFF6CB6FF;
    static final int SELECTION = 0xFF365A7A;
    static final int GOOD = 0xFF6BD36B;
    static final int BAD = 0xFFE5675F;
    static final int WARNING = 0xFFE8C35A;

    /** Height of the buttons. */
    static final int BUTTON = 12;

    private Theme() {
    }

    static void text(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
        graphics.text(font, text, x, y, color, false);
    }

    /** Width of every character in the terminal, so that columns line up. */
    static final int CELL = 6;

    static void monospaced(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) != ' ') {
                String letter = String.valueOf(text.charAt(i));
                graphics.text(font, letter, x + i * CELL + Math.max(0, (CELL - font.width(letter)) / 2), y, color, false);
            }
        }
    }

    /** The beginning of a text that fits in a width, with ".." if it does not all fit. */
    static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width(".."))) + "..";
    }

    /** Shows which part of a list is visible, if it does not fit. */
    static void scrollbar(GuiGraphicsExtractor graphics, Area area, int total, int visible, int first) {
        if (total > visible) {
            int size = Math.max(8, area.height() * visible / total);
            int y = area.y() + (area.height() - size) * first / (total - visible);
            graphics.fill(area.right() - 3, y, area.right() - 1, y + size, 0x80FFFFFF);
        }
    }

    static void button(GuiGraphicsExtractor graphics, Font font, Area area, String label, boolean hovered) {
        graphics.fill(area.x(), area.y(), area.right(), area.bottom(), hovered ? SELECTION : PANEL);
        graphics.outline(area.x(), area.y(), area.width(), area.height(), BORDER);
        text(graphics, font, fit(font, label, area.width() - 4),
                area.x() + Math.max(2, (area.width() - font.width(label)) / 2), area.y() + 2, TEXT);
    }
}
