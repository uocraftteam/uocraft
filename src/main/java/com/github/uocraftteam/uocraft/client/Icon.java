package com.github.uocraftteam.uocraft.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The pictures of the desktop, drawn pixel by pixel: each letter is a color. */
enum Icon {
    TERMINAL(
            "kkkkkkkkkkkk",
            "kwwwwwwwwwwk",
            "kkkkkkkkkkkk",
            "kddddddddddk",
            "kdgdddddddddk",
            "kddgdddddddk",
            "kdddgddddddk",
            "kddgdddddddk",
            "kdgdggggdddk",
            "kddddddddddk",
            "kkkkkkkkkkkk"),
    FILES(
            ".kkkk.......",
            "kyyyyk......",
            "kyyyyykkkkk.",
            "kooooooooook",
            "kyyyyyyyyyyk",
            "kyyyyyyyyyyk",
            "kyyyyyyyyyyk",
            "kyyyyyyyyyyk",
            "kooooooooook",
            ".kkkkkkkkkk."),
    EDITOR(
            ".kkkkkkk....",
            ".kwwwwwwk...",
            ".kwggggwwk..",
            ".kwwwwwwwk..",
            ".kwggggggk..",
            ".kwwwwwwwk..",
            ".kwgggwwkyk.",
            ".kwwwwwkyyk.",
            ".kwwwwwkok..",
            ".kkkkkkkk..."),
    BROWSER(
            "....kkkk....",
            "..kkbggbkk..",
            ".kbbggbbbbk.",
            ".kbgggbbwbk.",
            "kbbggbbbbbbk",
            "kbbbgbbggbbk",
            "kbbbbbggggbk",
            ".kbwbbbggbk.",
            ".kbbbbbgbbk.",
            "..kkbbbbkk..",
            "....kkkk...."),
    NETWORK(
            "....kkkk....",
            "....kggk....",
            "....kkkk....",
            ".....ww.....",
            ".....ww.....",
            "..wwwwwwww..",
            "..w......w..",
            "kkkk....kkkk",
            "kbbk....kbbk",
            "kbbk....kbbk",
            "kkkk....kkkk"),
    MESSAGES(
            "............",
            "kkkkkkkkkkkk",
            "kwwwwwwwwwwk",
            "kkwwwwwwwwkk",
            "kwkwwwwwwkwk",
            "kwwkwwwwkwwk",
            "kwwwkkkkwwwk",
            "kwwwwwwwwwwk",
            "kwwwwwwwwwwk",
            "kkkkkkkkkkkk"),
    PROCESSES(
            "kkkkkkkkkkkk",
            "kddddddddddk",
            "kdddddggdddk",
            "kdddddggdddk",
            "kdggddggdddk",
            "kdggddggdyyk",
            "kdggddggdyyk",
            "kdggbbggdyyk",
            "kdggbbggdyyk",
            "kdggbbggdyyk",
            "kkkkkkkkkkkk"),
    SERVER(
            ".kkkkkkkkkk.",
            ".kwwwwwwwwk.",
            ".kwggwddddk.",
            ".kwwwwwwwwk.",
            ".kkkkkkkkkk.",
            ".kwwwwwwwwk.",
            ".kwggwddddk.",
            ".kwwwwwwwwk.",
            ".kkkkkkkkkk.",
            ".kwyywddddk.",
            ".kkkkkkkkkk.");

    static final int WIDTH = 12;

    private final String[] rows;

    Icon(String... rows) {
        this.rows = rows;
    }

    private static int color(char letter) {
        return switch (letter) {
            case 'k' -> 0xFF0B0E12;
            case 'w' -> 0xFFE4E8EF;
            case 'd' -> 0xFF1E232B;
            case 'g' -> 0xFF6BD36B;
            case 'y' -> 0xFFF0C862;
            case 'o' -> 0xFFC9913A;
            case 'b' -> 0xFF4F9BE0;
            default -> 0;
        };
    }

    void draw(GuiGraphicsExtractor graphics, int x, int y) {
        for (int row = 0; row < rows.length; row++) {
            for (int column = 0; column < Math.min(WIDTH, rows[row].length()); column++) {
                int color = color(rows[row].charAt(column));
                if (color != 0) {
                    graphics.fill(x + column, y + row, x + column + 1, y + row + 1, color);
                }
            }
        }
    }
}
