package com.github.uocraftteam.uocraft.client.os;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** The look of the simulated system: its colours and the few pieces everything is drawn with. */
final class Draw {
    static final int BEZEL = 0xFF181A20;
    static final int DESKTOP_TOP = 0xFF1F4E6B;
    static final int DESKTOP_BOTTOM = 0xFF122338;
    static final int TASKBAR = 0xFF10151E;
    static final int WINDOW = 0xFFE4E7EC;
    static final int BORDER = 0xFF07090D;
    static final int TITLE = 0xFF2F6FAD;
    static final int TITLE_IDLE = 0xFF5A6474;
    static final int CONSOLE = 0xFF0E1218;
    static final int CONSOLE_TEXT = 0xFFD5E3D2;
    static final int TEXT = 0xFF1B2230;
    static final int MUTED = 0xFF6B7486;
    static final int LIGHT = 0xFFF2F4F8;
    static final int ACCENT = 0xFF45C6A0;
    static final int DANGER = 0xFFD9534F;
    static final int SELECTION = 0xFFB9D4F0;

    /** Width of a character cell of the terminal and the editor. */
    static final int CELL = 6;
    static final int LINE = 9;

    private static final String[] GLYPHS = new String[256];

    static {
        for (int i = 0; i < GLYPHS.length; i++) {
            GLYPHS[i] = String.valueOf((char) i);
        }
    }

    private Draw() {
    }

    static void clickSound() {
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F, 0.25F));
    }

    static String key(String name) {
        return "screen.uocraft.computer." + name;
    }

    static String text(String name, Object... arguments) {
        return Component.translatable(key(name), arguments).getString();
    }

    /** Monospaced text: every character in the middle of its cell. */
    static void mono(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c != ' ') {
                String glyph = c < GLYPHS.length ? GLYPHS[c] : String.valueOf(c);
                graphics.text(font, glyph, x + i * CELL + Math.max(0, (CELL - font.width(glyph)) / 2), y, color, false);
            }
        }
    }

    static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    /** Cuts the text with an ellipsis to fit in the width. */
    static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("..."))) + "...";
    }

    static int buttonWidth(Font font, String label) {
        return font.width(label) + 8;
    }

    static void button(GuiGraphicsExtractor graphics, Font font, String label, int x, int y, boolean hovered, int fill) {
        int width = buttonWidth(font, label);
        graphics.fill(x, y, x + width, y + 12, BORDER);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 11, hovered ? SELECTION : fill);
        graphics.fill(x + 1, y + 10, x + width - 1, y + 11, 0x30000000);
        graphics.text(font, label, x + 4, y + 2, TEXT, false);
    }

    /** A 12x12 pixel icon of one of the programs. */
    static void icon(GuiGraphicsExtractor graphics, App app, int x, int y) {
        switch (app) {
            case PACKAGES -> {
                graphics.fill(x, y + 2, x + 12, y + 12, BORDER);
                graphics.fill(x + 1, y + 3, x + 11, y + 11, 0xFFB98B5E);
                graphics.fill(x + 1, y + 3, x + 11, y + 5, 0xFFD9AE80);
                graphics.fill(x + 5, y + 3, x + 7, y + 8, ACCENT);
            }
            case TERMINAL -> {
                graphics.fill(x, y + 1, x + 12, y + 11, BORDER);
                graphics.fill(x + 1, y + 2, x + 11, y + 10, CONSOLE);
                graphics.fill(x + 2, y + 3, x + 3, y + 4, ACCENT);
                graphics.fill(x + 3, y + 4, x + 4, y + 5, ACCENT);
                graphics.fill(x + 4, y + 5, x + 5, y + 6, ACCENT);
                graphics.fill(x + 3, y + 6, x + 4, y + 7, ACCENT);
                graphics.fill(x + 2, y + 7, x + 3, y + 8, ACCENT);
                graphics.fill(x + 6, y + 7, x + 10, y + 8, LIGHT);
            }
            case EDITOR -> {
                graphics.fill(x + 1, y, x + 11, y + 12, BORDER);
                graphics.fill(x + 2, y + 1, x + 10, y + 11, LIGHT);
                for (int i = 0; i < 4; i++) {
                    graphics.fill(x + 3, y + 2 + i * 2, x + 4, y + 3 + i * 2, DANGER);
                    graphics.fill(x + 5, y + 2 + i * 2, x + 9 - i % 2 * 2, y + 3 + i * 2, TITLE);
                }
            }
            case FILES -> {
                graphics.fill(x, y + 1, x + 6, y + 4, 0xFFB07A1E);
                graphics.fill(x, y + 3, x + 12, y + 11, 0xFFB07A1E);
                graphics.fill(x + 1, y + 4, x + 11, y + 10, 0xFFF2C14E);
                graphics.fill(x + 1, y + 4, x + 11, y + 5, 0xFFFFDE8A);
            }
            case MONITOR -> {
                graphics.fill(x, y + 1, x + 12, y + 11, BORDER);
                graphics.fill(x + 1, y + 2, x + 11, y + 10, CONSOLE);
                int[] bars = {3, 5, 2, 6, 4};
                for (int i = 0; i < bars.length; i++) {
                    graphics.fill(x + 1 + i * 2, y + 10 - bars[i], x + 2 + i * 2, y + 10, ACCENT);
                }
            }
        }
    }
}
