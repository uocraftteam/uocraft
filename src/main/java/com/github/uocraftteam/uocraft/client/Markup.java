package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.WebAddress;
import net.minecraft.client.gui.Font;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The tiny markup of the pages of the local network. It is not HTML: "# title", "## subtitle", "- item", paragraphs
 * and "[text](computer/page)" links, which only lead to computers of the game.
 */
final class Markup {
    /** A piece of a line, placed relative to the top left corner of the page. */
    record Piece(String text, int x, int y, int color, @Nullable String link) {
    }

    record Page(List<Piece> pieces, int height) {
    }

    private static final int LINE = 10;

    private Markup() {
    }

    /** @param host the computer the page comes from, for the links that start with "/" */
    static Page layout(Font font, List<String> source, String host, int width) {
        List<Piece> pieces = new ArrayList<>();
        int y = 0;
        for (String raw : source) {
            String line = raw.strip();
            int color = Theme.TEXT;
            int indent = 0;
            if (line.isEmpty()) {
                y += LINE / 2;
                continue;
            }
            if (line.startsWith("## ")) {
                color = Theme.ACCENT;
                line = line.substring(3);
            } else if (line.startsWith("# ")) {
                color = Theme.WARNING;
                line = line.substring(2);
                y += 2;
            } else if (line.startsWith("- ")) {
                pieces.add(new Piece("•", 2, y, Theme.MUTED, null));
                indent = 10;
                line = line.substring(2);
            }
            int[] at = {indent, y};
            int done = 0;
            for (int open = line.indexOf('['); open >= 0; open = line.indexOf('[', open + 1)) {
                int middle = line.indexOf("](", open + 1);
                int close = middle < 0 ? -1 : line.indexOf(')', middle + 2);
                if (close < 0) {
                    break;
                }
                String label = line.substring(open + 1, middle);
                String target = line.substring(middle + 2, close);
                if (label.isEmpty() || label.indexOf('[') >= 0 || target.isEmpty() || target.indexOf(' ') >= 0) {
                    continue;
                }
                flow(font, pieces, line.substring(done, open), color, null, at, indent, width);
                WebAddress address = WebAddress.parse(target.startsWith("/") ? host + target : target);
                flow(font, pieces, label, address == null ? color : Theme.LINK,
                        address == null ? null : address.toString(), at, indent, width);
                done = close + 1;
                open = close;
            }
            flow(font, pieces, line.substring(done), color, null, at, indent, width);
            y = at[1] + LINE + (raw.strip().startsWith("# ") ? 3 : 1);
        }
        return new Page(pieces, y);
    }

    /** Places words one after another from {@code at}, going to the next line when they do not fit. */
    private static void flow(Font font, List<Piece> pieces, String text, int color, @Nullable String link, int[] at,
                             int indent, int width) {
        for (int from = 0; from < text.length(); ) {
            int space = text.indexOf(' ', from);
            int end = space < 0 ? text.length() : space + 1;
            String rest = text.substring(from, end);
            from = end;
            while (!rest.isEmpty()) {
                if (at[0] > indent && at[0] + font.width(rest.stripTrailing()) > width) {
                    at[0] = indent;
                    at[1] += LINE;
                }
                String part = font.plainSubstrByWidth(rest, Math.max(8, width - at[0]));
                if (part.isEmpty() || part.length() >= rest.stripTrailing().length()) {
                    part = rest;
                }
                pieces.add(new Piece(part, at[0], at[1], color, link));
                at[0] += font.width(part);
                rest = rest.substring(part.length());
            }
        }
    }
}
