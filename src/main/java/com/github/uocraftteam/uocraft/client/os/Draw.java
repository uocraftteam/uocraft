package com.github.uocraftteam.uocraft.client.os;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The look of the system: its colours and the few shapes everything is drawn with. */
final class Draw {
    static final int INK = 0xFFE6EDF3;
    static final int DIM = 0xFF8B98A5;
    static final int PANEL = 0xFF1B232D;
    static final int DEEP = 0xFF0D1218;
    static final int RAISED = 0xFF2B3645;
    static final int HOVER = 0xFF3D4C61;
    static final int LINE = 0xFF46566B;
    static final int ACCENT = 0xFF2FBF9B;
    static final int ACCENT_DARK = 0xFF1C6B5A;
    static final int WARNING = 0xFFF2C14E;
    static final int ERROR = 0xFFFF7B72;
    static final int SELECTION = 0xFF2F5D8A;

    /** Width and height of a character of the fixed width grid. */
    static final int CELL = 6;
    static final int ROW = 10;

    private Draw() {
    }

    static void text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        g.text(font, text, x, y, color, false);
    }

    /** Text cut with dots when it does not fit; true if it had to be. */
    static boolean fit(GuiGraphicsExtractor g, Font font, String text, int x, int y, int width, int color) {
        boolean cut = font.width(text) > width;
        text(g, font, cut ? font.plainSubstrByWidth(text, Math.max(0, width - font.width(".."))) + ".." : text,
                x, y, color);
        return cut;
    }

    /** Text on a fixed width grid, so that columns line up. */
    static void mono(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c != ' ') {
                String glyph = String.valueOf(c);
                g.text(font, glyph, x + i * CELL + Math.max(0, (CELL - font.width(glyph)) / 2), y, color, false);
            }
        }
    }

    static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int border) {
        g.fill(x, y, x + w, y + h, fill);
        g.outline(x, y, w, h, border);
    }

    static void scrollbar(GuiGraphicsExtractor g, int x, int y, int height, int total, int visible, int first) {
        if (total > visible) {
            g.fill(x, y, x + 2, y + height, DEEP);
            int thumb = Math.max(6, height * visible / total);
            int top = y + (height - thumb) * first / (total - visible);
            g.fill(x, top, x + 2, top + thumb, LINE);
        }
    }
}
