package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.network.ComputerActionPayload;
import com.github.uocraftteam.uocraft.network.ComputerReplyPayload;
import com.github.uocraftteam.uocraft.network.ComputerStatePayload;
import com.github.uocraftteam.uocraft.os.Limits;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** A terminal: the screen comes from the server; the line being typed stays here until Enter. */
final class TerminalWindow extends Window {
    private record Row(int start, String text) {
    }

    final int id;
    private final StringBuilder input = new StringBuilder();
    private int cursor;
    /** Lines scrolled up from the bottom. */
    private int scrolled;
    /** Position in the history while going through it with the arrows, or -1. */
    private int recalled = -1;
    /** The line Tab was pressed on, while the answer is on its way. */
    private @Nullable String completing;
    /** What Tab offered when there was more than one thing. */
    private String candidates = "";

    /** The selection, in positions counted since the screen was cleared, so that new output does not move it. */
    private long anchor = -1;
    private long head = -1;
    private int generation;

    // What was last drawn, to know what the mouse points at
    private List<Row> rows = List.of();
    private int first;

    TerminalWindow(Desktop desktop, int id) {
        super(desktop, App.TERMINAL, 252, 148);
        this.id = id;
    }

    @Override
    String title() {
        return app.title() + " " + id;
    }

    private ComputerStatePayload.@Nullable Term term() {
        return desktop.state().terminals().stream()
                .filter(term -> term.id() == id)
                .findFirst().orElse(null);
    }

    private String screen() {
        ComputerStatePayload.Term term = term();
        return term == null ? "" : term.screen();
    }

    /** Where the text on screen starts, counted since it was cleared. */
    private long base() {
        ComputerStatePayload.Term term = term();
        return term == null ? 0 : term.written() - term.screen().length();
    }

    /** Everything shown: the screen, the line being typed and what Tab offered. */
    private String all() {
        return screen() + input + (candidates.isEmpty() ? "" : "\n" + candidates);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Font font, boolean focused, int mouseX, int mouseY) {
        int left = contentX();
        int top = contentY();
        graphics.fill(left, top, left + contentWidth(), top + contentHeight(), Draw.CONSOLE);

        ComputerStatePayload.Term term = term();
        if (term != null && term.generation() != generation) {
            generation = term.generation();
            anchor = head = -1;
        }
        int columns = Math.max(1, (contentWidth() - 8) / Draw.CELL);
        int visible = Math.max(1, (contentHeight() - 3) / Draw.LINE);
        String all = all();
        int cursorAt = screen().length() + cursor;

        List<Row> lines = new ArrayList<>();
        int cursorLine = 0;
        int cursorColumn = 0;
        int start = 0;
        while (true) {
            int end = all.indexOf('\n', start);
            boolean last = end < 0;
            if (last) {
                end = all.length();
            }
            // Long lines go on in the next row
            int from = start;
            do {
                int to = Math.min(end, from + columns);
                if (cursorAt >= from && (cursorAt < to || cursorAt == end && to == end)) {
                    cursorLine = lines.size();
                    cursorColumn = cursorAt - from;
                }
                lines.add(new Row(from, all.substring(from, to)));
                from = to;
            } while (from < end);
            if (last) {
                break;
            }
            start = end + 1;
        }
        rows = lines;

        scrolled = Math.clamp(scrolled, 0, Math.max(0, lines.size() - visible));
        first = Math.max(0, lines.size() - visible - scrolled);
        long from = Math.min(anchor, head) - base();
        long to = Math.max(anchor, head) - base();
        for (int i = first; i < Math.min(lines.size(), first + visible); i++) {
            Row row = lines.get(i);
            int y = top + 2 + (i - first) * Draw.LINE;
            if (anchor >= 0 && from < row.start + row.text.length() + 1 && to > row.start) {
                int a = (int) Math.clamp(from - row.start, 0, row.text.length());
                int b = (int) Math.clamp(to - row.start, 0, columns);
                graphics.fill(left + 3 + a * Draw.CELL, y - 1, left + 3 + b * Draw.CELL, y + 8, 0xFF2F5A8F);
            }
            Draw.mono(graphics, font, row.text, left + 3, y, Draw.CONSOLE_TEXT);
        }
        if (focused && cursorLine >= first && cursorLine < first + visible && Util.getMillis() / 500 % 2 == 0) {
            int x = left + 3 + cursorColumn * Draw.CELL;
            int y = top + 2 + (cursorLine - first) * Draw.LINE;
            graphics.fill(x, y + 8, x + Draw.CELL - 1, y + 9, Draw.ACCENT);
        }
        if (lines.size() > visible) {
            int track = contentHeight() - 2;
            int thumb = Math.max(8, track * visible / lines.size());
            int y = top + 1 + (track - thumb) * first / (lines.size() - visible);
            graphics.fill(left + contentWidth() - 3, y, left + contentWidth() - 1, y + thumb, 0x80FFFFFF);
        }
    }

    /** The position in {@link #all} under the mouse. */
    private int position(double mouseX, double mouseY) {
        if (rows.isEmpty()) {
            return 0;
        }
        int line = first + (int) Math.floor((mouseY - contentY() - 2) / Draw.LINE);
        if (line < 0) {
            return 0;
        }
        Row row = rows.get(Math.min(line, rows.size() - 1));
        if (line >= rows.size()) {
            return row.start + row.text.length();
        }
        int column = (int) Math.round((mouseX - contentX() - 3) / Draw.CELL);
        return row.start + Math.clamp(column, 0, row.text.length());
    }

    @Override
    void click(Font font, double mouseX, double mouseY, boolean doubleClick) {
        String all = all();
        int at = Math.min(position(mouseX, mouseY), all.length());
        int from = at;
        int to = at;
        if (doubleClick) {
            while (from > 0 && !Character.isWhitespace(all.charAt(from - 1))) {
                from--;
            }
            while (to < all.length() && !Character.isWhitespace(all.charAt(to))) {
                to++;
            }
        }
        anchor = base() + from;
        head = base() + to;
    }

    @Override
    void drag(Font font, double mouseX, double mouseY) {
        if (mouseY < contentY()) {
            scrolled++;
        } else if (mouseY > contentY() + contentHeight()) {
            scrolled--;
        }
        head = base() + position(mouseX, mouseY);
    }

    private void copy() {
        String all = all();
        int from = (int) Math.clamp(Math.min(anchor, head) - base(), 0, all.length());
        int to = (int) Math.clamp(Math.max(anchor, head) - base(), 0, all.length());
        if (anchor >= 0 && to > from) {
            Minecraft.getInstance().keyboardHandler.setClipboard(all.substring(from, to));
        }
    }

    @Override
    void scroll(double amount) {
        scrolled += (int) Math.signum(amount) * 3;
    }

    private void set(String text) {
        input.setLength(0);
        input.append(text);
        cursor = input.length();
        edited();
    }

    /** Back to the bottom, without selection nor candidates. */
    private void edited() {
        scrolled = 0;
        anchor = head = -1;
        candidates = "";
        completing = null;
    }

    private void insert(String text) {
        String part = text.substring(0, Math.min(text.length(), Math.max(0, Limits.MAX_LINE - 1 - input.length())));
        input.insert(cursor, part);
        cursor += part.length();
        edited();
    }

    @Override
    void type(String text) {
        insert(text);
    }

    private void enter() {
        desktop.send(ComputerActionPayload.Action.INPUT, id, input.toString(), "");
        set("");
        recalled = -1;
    }

    private void recall(int direction) {
        List<String> history = desktop.state().history();
        if (history.isEmpty()) {
            return;
        }
        int position = recalled < 0 ? history.size() : recalled;
        position = Math.clamp(position + direction, 0, history.size());
        recalled = position == history.size() ? -1 : position;
        set(recalled < 0 ? "" : history.get(recalled));
    }

    @Override
    void reply(ComputerReplyPayload reply) {
        if (reply.kind() != ComputerReplyPayload.Kind.COMPLETION || !reply.path().equals(completing)
                || !input.substring(0, cursor).equals(completing)) {
            return;
        }
        String typed = completing;
        completing = null;
        List<String> found = reply.content().lines().toList();
        if (found.isEmpty()) {
            return;
        }
        String common = found.getFirst();
        for (String other : found) {
            int length = 0;
            while (length < Math.min(common.length(), other.length()) && common.charAt(length) == other.charAt(length)) {
                length++;
            }
            common = common.substring(0, length);
        }
        String rest = input.substring(cursor);
        if (common.length() > typed.length()) {
            set(common + rest);
            cursor = common.length();
        } else if (found.size() > 1) {
            StringBuilder names = new StringBuilder();
            for (String candidate : found) {
                String text = candidate.stripTrailing();
                int cut = Math.max(text.lastIndexOf(' '), text.lastIndexOf('/', text.length() - 2));
                names.append(text.substring(cut + 1)).append("  ");
            }
            candidates = names.toString().stripTrailing();
            scrolled = 0;
        }
    }

    @Override
    void key(KeyEvent event) {
        if (event.hasControlDown()) {
            switch (event.shortcutKey()) {
                case 'c' -> {
                    if (event.hasShiftDown()) {
                        copy();
                    } else {
                        // Gives up the line being typed and stops what runs
                        desktop.send(ComputerActionPayload.Action.INTERRUPT, id, "", "");
                        set("");
                        recalled = -1;
                    }
                }
                case 'd' -> {
                    if (input.isEmpty()) {
                        desktop.send(ComputerActionPayload.Action.END_INPUT, id, "", "");
                    }
                }
                case 'l' -> {
                    edited();
                    desktop.send(ComputerActionPayload.Action.CLEAR, id, "", "");
                }
                case 'a' -> cursor = 0;
                case 'e' -> cursor = input.length();
                case 'u' -> set("");
                case 'v' -> paste();
                default -> {
                }
            }
            return;
        }
        switch (event.key()) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> enter();
            case InputConstants.KEY_TAB -> {
                completing = input.substring(0, cursor);
                desktop.send(ComputerActionPayload.Action.COMPLETE, id, completing, "");
            }
            case InputConstants.KEY_BACKSPACE -> {
                if (cursor > 0) {
                    input.deleteCharAt(--cursor);
                    edited();
                }
            }
            case InputConstants.KEY_DELETE -> {
                if (cursor < input.length()) {
                    input.deleteCharAt(cursor);
                    edited();
                }
            }
            case InputConstants.KEY_LEFT -> cursor = Math.max(0, cursor - 1);
            case InputConstants.KEY_RIGHT -> cursor = Math.min(input.length(), cursor + 1);
            case InputConstants.KEY_HOME -> cursor = 0;
            case InputConstants.KEY_END -> cursor = input.length();
            case InputConstants.KEY_UP -> recall(-1);
            case InputConstants.KEY_DOWN -> recall(1);
            case InputConstants.KEY_PAGEUP -> scrolled += 8;
            case InputConstants.KEY_PAGEDOWN -> scrolled -= 8;
            default -> {
            }
        }
    }

    private void paste() {
        String clipboard = Minecraft.getInstance().keyboardHandler.getClipboard().replace("\r", "").replace("\t", " ");
        String[] lines = clipboard.split("\n", -1);
        // Every complete line is entered, a few at most
        for (int i = 0; i < Math.min(lines.length, Limits.MAX_PENDING_INPUT); i++) {
            insert(lines[i]);
            if (i < lines.length - 1) {
                enter();
            }
        }
    }

    @Override
    void closed() {
        desktop.send(ComputerActionPayload.Action.CLOSE_TERMINAL, id, "", "");
    }
}
