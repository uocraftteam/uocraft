package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.network.ComputerActionPayload;
import com.github.uocraftteam.uocraft.network.ComputerReplyPayload;
import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.github.uocraftteam.uocraft.os.shell.ParseException;
import com.github.uocraftteam.uocraft.os.shell.Parser;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/** A text editor with line numbers and colours for scripts, which saves and runs them. */
final class EditorWindow extends Window {
    private static final int STATUS = 11;
    private static final int GUTTER = 3 * Draw.CELL + 4;
    /** Changes that can be undone. */
    private static final int HISTORY = 100;
    private static final Set<String> KEYWORDS = Set.of("if", "then", "elif", "else", "fi", "for", "in", "do", "done",
            "while", "until", "case", "esac", "function", "return", "local", "break", "continue", "exit");
    private static final int KEYWORD = 0xFF7B3FB0;
    private static final int STRING = 0xFFA0461E;
    private static final int VARIABLE = 0xFF1F63C4;
    private static final int COMMENT = 0xFF3C8A5A;

    private record Snapshot(String text, int row, int column) {
    }

    /** What the last change was, so that a run of typed letters is undone at once. */
    private enum Change {
        TYPE, ERASE, OTHER
    }

    /** The name field: an absolute path, or one relative to the home directory. */
    private final StringBuilder name = new StringBuilder();
    private final List<StringBuilder> lines = new ArrayList<>();
    private final Toolbar toolbar = new Toolbar();
    private final Deque<Snapshot> undo = new ArrayDeque<>();
    private final Deque<Snapshot> redo = new ArrayDeque<>();
    private @Nullable Change last;
    private int row;
    private int column;
    /** The other end of the selection, or -1 without one. */
    private int anchorRow = -1;
    private int anchorColumn;
    private int firstRow;
    private int firstColumn;
    private int textTop;
    private boolean naming;
    private boolean modified;
    /** The text as it is on disk. */
    private String saved = "";
    private boolean loading;
    private boolean followCursor;
    /** Whether closing with unsaved text has been asked for once. */
    private boolean discarding;
    /** Run once the save that is on its way is confirmed. */
    private boolean runAfterSaving;
    private int errorLine = -1;
    private String error = "";

    EditorWindow(Desktop desktop, @Nullable String path) {
        super(desktop, App.EDITOR, 262, 160);
        if (path == null) {
            naming = true;
            setText("#!/bin/sh\n\n");
            row = 1;
            saved = text();
        } else {
            name.append(path);
            loading = true;
            setText("");
            desktop.send(ComputerActionPayload.Action.READ, path);
        }
    }

    /** The absolute path of the file, or an empty string while it has no name. */
    String path() {
        if (name.isEmpty()) {
            return "";
        }
        return name.charAt(0) == '/' ? name.toString() : FileSystem.HOME + "/" + name;
    }

    @Override
    String title() {
        return (modified ? "* " : "") + (name.isEmpty() ? app.title() : FileSystem.name(path()));
    }

    @Override
    boolean unsaved() {
        return modified;
    }

    private void setText(String text) {
        lines.clear();
        Arrays.stream(text.split("\n", -1)).forEach(line -> lines.add(new StringBuilder(line)));
        // The last line break does not make an empty line on screen
        if (lines.size() > 1 && lines.getLast().isEmpty()) {
            lines.removeLast();
        }
        row = Math.clamp(row, 0, lines.size() - 1);
        column = Math.clamp(column, 0, lines.get(row).length());
        anchorRow = -1;
        check();
    }

    private String text() {
        StringBuilder text = new StringBuilder();
        lines.forEach(line -> text.append(line).append('\n'));
        return text.toString();
    }

    /** Looks for syntax errors in scripts. */
    private void check() {
        errorLine = -1;
        String path = path();
        if (!path.endsWith(".sh") && !lines.getFirst().toString().startsWith("#!")) {
            return;
        }
        try {
            Parser.parse(text());
        } catch (ParseException e) {
            errorLine = Math.clamp(e.line() - 1, 0, lines.size() - 1);
            error = e.getMessage();
        }
    }

    private void save(boolean run) {
        if (name.isEmpty()) {
            naming = true;
            return;
        }
        if (loading) {
            return;
        }
        String text = text();
        if (text.length() > Limits.MAX_FILE_SIZE) {
            desktop.warn(Draw.text("too_large"));
            return;
        }
        runAfterSaving = run;
        desktop.send(ComputerActionPayload.Action.WRITE, 0, path(), text);
    }

    @Override
    void reply(ComputerReplyPayload reply) {
        if (!reply.path().equals(path())) {
            return;
        }
        if (reply.kind() == ComputerReplyPayload.Kind.FILE && loading) {
            loading = false;
            setText(reply.content());
            saved = text();
        } else if (reply.kind() == ComputerReplyPayload.Kind.SAVED) {
            saved = text();
            modified = false;
            check();
            if (runAfterSaving) {
                runAfterSaving = false;
                desktop.send(ComputerActionPayload.Action.RUN, path());
            }
        }
    }

    private int rows() {
        return Math.max(1, (contentY() + contentHeight() - STATUS - textTop) / Draw.LINE);
    }

    private int columns() {
        return Math.max(1, (contentWidth() - GUTTER - 6) / Draw.CELL);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Font font, boolean focused, int mouseX, int mouseY) {
        int left = contentX();
        int top = contentY();
        int bar = toolbar.layout(font, List.of(
                new Toolbar.Button(Draw.text("save"), () -> save(false)),
                new Toolbar.Button(Draw.text("run"), 0xFFBFEBD9, () -> save(true))), left, top, contentWidth());
        toolbar.draw(graphics, font, mouseX, mouseY);

        int field = toolbar.end() + 2;
        int fieldTop = top + bar - 14;
        int fieldEnd = left + contentWidth() - 2;
        graphics.fill(field, fieldTop, fieldEnd, fieldTop + 12, naming ? Draw.TITLE : 0xFFB4BAC6);
        graphics.fill(field + 1, fieldTop + 1, fieldEnd - 1, fieldTop + 11, 0xFFFFFFFF);
        String shown = name.toString();
        while (!shown.isEmpty() && font.width("..." + shown) > fieldEnd - field - 12) {
            shown = shown.substring(1);
        }
        if (shown.length() < name.length()) {
            shown = "..." + shown;
        }
        if (name.isEmpty() && !naming) {
            graphics.text(font, Draw.fit(font, Draw.text("name"), fieldEnd - field - 6), field + 3, fieldTop + 2, Draw.MUTED, false);
        } else {
            graphics.text(font, shown + (naming && focused && Util.getMillis() / 500 % 2 == 0 ? "_" : ""),
                    field + 3, fieldTop + 2, Draw.TEXT, false);
        }

        textTop = top + bar;
        int textBottom = top + contentHeight() - STATUS;
        graphics.fill(left, textTop, left + contentWidth(), textBottom, 0xFFFFFFFF);
        graphics.fill(left, textTop, left + GUTTER, textBottom, 0xFFDADEE6);

        if (followCursor) {
            followCursor = false;
            firstRow = Math.clamp(firstRow, Math.max(0, row - rows() + 1), row);
            firstColumn = Math.clamp(firstColumn, Math.max(0, column - columns() + 1), column);
        }
        firstRow = Math.clamp(firstRow, 0, Math.max(0, lines.size() - 1));
        boolean script = path().endsWith(".sh") || lines.getFirst().toString().startsWith("#!")
                || !path().contains(".") && !path().isEmpty();
        char quote = 0;
        for (int i = 0; i < Math.min(lines.size(), firstRow + rows()); i++) {
            String line = lines.get(i).toString();
            int[] colors = new int[line.length()];
            quote = script ? colour(line, quote, colors) : 0;
            if (i < firstRow) {
                continue; // Only to know whether a string is open
            }
            int y = textTop + 1 + (i - firstRow) * Draw.LINE;
            if (i == errorLine) {
                graphics.fill(left, y - 1, left + contentWidth(), y + 8, 0xFFF6C9C7);
            } else if (i == row && !naming) {
                graphics.fill(left + GUTTER, y - 1, left + contentWidth(), y + 8, 0xFFEAF2FB);
            }
            selection(graphics, i, y, line.length());
            String number = Integer.toString(i + 1);
            Draw.mono(graphics, font, number, left + GUTTER - 2 - number.length() * Draw.CELL, y,
                    i == errorLine ? Draw.DANGER : Draw.MUTED);
            for (int c = firstColumn; c < Math.min(line.length(), firstColumn + columns() + 1); c++) {
                Draw.mono(graphics, font, String.valueOf(line.charAt(c)), left + GUTTER + 3 + (c - firstColumn) * Draw.CELL,
                        y, colors[c] == 0 ? Draw.TEXT : colors[c]);
            }
            if (i == row && focused && !naming && Util.getMillis() / 500 % 2 == 0 && column >= firstColumn) {
                int x = left + GUTTER + 3 + (column - firstColumn) * Draw.CELL;
                graphics.fill(x - 1, y - 1, x, y + 8, Draw.TEXT);
            }
        }

        String status = loading ? "..." : Draw.text(modified ? "unsaved" : "saved") + "  " + (row + 1) + ":" + (column + 1);
        graphics.text(font, status, left + 3, textBottom + 2, modified ? Draw.DANGER : Draw.MUTED, false);
        String hint = errorLine >= 0 ? Draw.text("error_line", errorLine + 1) + " " + error : Draw.text("save_hint");
        int room = contentWidth() - font.width(status) - 12;
        String cut = Draw.fit(font, hint, room);
        if (room > 30) {
            graphics.text(font, cut, left + contentWidth() - font.width(cut) - 3, textBottom + 2,
                    errorLine >= 0 ? Draw.DANGER : Draw.MUTED, false);
        }
        if (!cut.equals(hint) && Draw.inside(mouseX, mouseY, left, textBottom, contentWidth(), STATUS)) {
            graphics.setTooltipForNextFrame(font, net.minecraft.network.chat.Component.literal(hint), mouseX, mouseY);
        }
    }

    /**
     * Fills in the colour of each character of a line of script.
     *
     * @param quote the quote that was open at the start of the line, or 0
     * @return the quote still open at the end
     */
    private static char colour(String line, char quote, int[] colors) {
        int i = 0;
        while (i < line.length()) {
            char c = line.charAt(i);
            if (c == '\\' && quote != '\'') {
                i += 2;
                continue;
            }
            if (quote != 0 && c == quote) {
                colors[i++] = STRING;
                quote = 0;
                continue;
            }
            if (c == '$' && quote != '\'' && i + 1 < line.length()) {
                int end = i + 1;
                if (line.charAt(end) == '{') {
                    int close = line.indexOf('}', end);
                    end = close < 0 ? line.length() : close + 1;
                } else if (Character.isLetter(line.charAt(end)) || line.charAt(end) == '_') {
                    while (end < line.length() && (Character.isLetterOrDigit(line.charAt(end)) || line.charAt(end) == '_')) {
                        end++;
                    }
                } else if (line.charAt(end) != '(') {
                    end++;
                }
                Arrays.fill(colors, i, end, VARIABLE);
                i = end;
                continue;
            }
            if (quote != 0) {
                colors[i++] = STRING;
            } else if (c == '\'' || c == '"') {
                quote = c;
                colors[i++] = STRING;
            } else if (c == '#' && (i == 0 || " \t;".indexOf(line.charAt(i - 1)) >= 0)) {
                Arrays.fill(colors, i, line.length(), COMMENT);
                break;
            } else if (Character.isLetter(c)) {
                int end = i;
                while (end < line.length() && (Character.isLetterOrDigit(line.charAt(end)) || "_-./".indexOf(line.charAt(end)) >= 0)) {
                    end++;
                }
                if (KEYWORDS.contains(line.substring(i, end)) && (i == 0 || " \t;|&()".indexOf(line.charAt(i - 1)) >= 0)) {
                    Arrays.fill(colors, i, end, KEYWORD);
                }
                i = end;
            } else {
                i++;
            }
        }
        return quote;
    }

    // Selection

    private boolean selecting() {
        return anchorRow >= 0 && (anchorRow != row || anchorColumn != column);
    }

    /** Start row and column, then end row and column. */
    private int[] range() {
        boolean forward = anchorRow < row || anchorRow == row && anchorColumn <= column;
        return forward ? new int[]{anchorRow, anchorColumn, row, column} : new int[]{row, column, anchorRow, anchorColumn};
    }

    private void selection(GuiGraphicsExtractor graphics, int line, int y, int length) {
        if (!selecting()) {
            return;
        }
        int[] range = range();
        if (line < range[0] || line > range[2]) {
            return;
        }
        int from = line == range[0] ? range[1] : 0;
        int to = line == range[2] ? range[3] : length + 1;
        int left = contentX() + GUTTER + 3;
        from = Math.clamp(from - firstColumn, 0, columns());
        to = Math.clamp(to - firstColumn, 0, columns());
        graphics.fill(left + from * Draw.CELL, y - 1, left + to * Draw.CELL, y + 8, Draw.SELECTION);
    }

    private String selected() {
        int[] range = range();
        if (range[0] == range[2]) {
            return lines.get(range[0]).substring(range[1], range[3]);
        }
        StringBuilder text = new StringBuilder(lines.get(range[0]).substring(range[1])).append('\n');
        for (int i = range[0] + 1; i < range[2]; i++) {
            text.append(lines.get(i)).append('\n');
        }
        return text.append(lines.get(range[2]), 0, range[3]).toString();
    }

    /** Removes the selected text, without recording it. */
    private void removeSelection() {
        if (!selecting()) {
            anchorRow = -1;
            return;
        }
        int[] range = range();
        String rest = lines.get(range[2]).substring(range[3]);
        lines.get(range[0]).setLength(range[1]);
        lines.get(range[0]).append(rest);
        lines.subList(range[0] + 1, range[2] + 1).clear();
        row = range[0];
        column = range[1];
        anchorRow = -1;
    }

    // Changes

    private void record(Change change) {
        if (change != last || change == Change.OTHER || undo.isEmpty()) {
            undo.addLast(new Snapshot(text(), row, column));
            if (undo.size() > HISTORY) {
                undo.removeFirst();
            }
        }
        last = change;
        redo.clear();
    }

    private void changed() {
        discarding = false;
        modified = !text().equals(saved);
        followCursor = true;
        check();
    }

    private void restore(Deque<Snapshot> from, Deque<Snapshot> to) {
        Snapshot snapshot = from.pollLast();
        if (snapshot == null) {
            return;
        }
        to.addLast(new Snapshot(text(), row, column));
        row = snapshot.row;
        column = snapshot.column;
        setText(snapshot.text);
        last = null;
        changed();
    }

    private void insert(String text, Change change) {
        int removed = selecting() ? selected().length() : 0;
        if (text().length() - removed + text.length() > Limits.MAX_FILE_SIZE) {
            desktop.warn(Draw.text("too_large"));
            return;
        }
        record(selecting() ? Change.OTHER : change);
        removeSelection();
        for (char c : text.toCharArray()) {
            if (c == '\n') {
                StringBuilder line = lines.get(row);
                StringBuilder rest = new StringBuilder(line.substring(column));
                line.setLength(column);
                lines.add(++row, rest);
                column = 0;
            } else {
                lines.get(row).insert(column++, c);
            }
        }
        changed();
    }

    /** Backspace, or delete with {@code forward}. */
    private void erase(boolean forward) {
        if (selecting()) {
            record(Change.OTHER);
            removeSelection();
            changed();
            return;
        }
        anchorRow = -1;
        if (forward ? column == lines.get(row).length() && row == lines.size() - 1 : column == 0 && row == 0) {
            return;
        }
        record(Change.ERASE);
        if (forward) {
            if (column < lines.get(row).length()) {
                lines.get(row).deleteCharAt(column);
            } else {
                lines.get(row).append(lines.remove(row + 1));
            }
        } else if (column > 0) {
            lines.get(row).deleteCharAt(--column);
        } else {
            StringBuilder line = lines.remove(row--);
            column = lines.get(row).length();
            lines.get(row).append(line);
        }
        changed();
    }

    private void move(int newRow, int newColumn, boolean extend) {
        if (!extend) {
            anchorRow = -1;
        } else if (anchorRow < 0) {
            anchorRow = row;
            anchorColumn = column;
        }
        row = Math.clamp(newRow, 0, lines.size() - 1);
        column = Math.clamp(newColumn, 0, lines.get(row).length());
        followCursor = true;
        last = null;
    }

    // Input

    private int rowAt(double mouseY) {
        return Math.clamp(firstRow + (int) Math.floor((mouseY - textTop - 1) / Draw.LINE), 0, lines.size() - 1);
    }

    private int columnAt(double mouseX) {
        return firstColumn + (int) Math.round((mouseX - contentX() - GUTTER - 3) / Draw.CELL);
    }

    @Override
    void click(Font font, double mouseX, double mouseY, boolean doubleClick) {
        if (mouseY < textTop) {
            if (!toolbar.click(mouseX, mouseY) && mouseX >= toolbar.end()) {
                naming = true;
            }
            return;
        }
        naming = false;
        if (loading) {
            return;
        }
        move(rowAt(mouseY), columnAt(mouseX), Minecraft.getInstance().hasShiftDown());
        if (doubleClick) {
            String line = lines.get(row).toString();
            int from = column;
            int to = column;
            while (from > 0 && Character.isLetterOrDigit(line.charAt(from - 1))) {
                from--;
            }
            while (to < line.length() && Character.isLetterOrDigit(line.charAt(to))) {
                to++;
            }
            anchorRow = row;
            anchorColumn = from;
            column = to;
        } else if (anchorRow < 0) {
            anchorRow = row;
            anchorColumn = column;
        }
    }

    @Override
    void drag(Font font, double mouseX, double mouseY) {
        if (naming || loading) {
            return;
        }
        if (mouseY < textTop) {
            firstRow = Math.max(0, firstRow - 1);
        }
        move(rowAt(mouseY), columnAt(mouseX), true);
    }

    @Override
    void scroll(double amount) {
        firstRow = Math.clamp(firstRow - (int) Math.signum(amount) * 3, 0, Math.max(0, lines.size() - 1));
    }

    @Override
    boolean mayClose() {
        if (!modified || discarding) {
            return true;
        }
        discarding = true;
        desktop.warn(Draw.text("discard"));
        return false;
    }

    @Override
    void type(String text) {
        if (naming) {
            if (text.matches("[A-Za-z0-9._+/-]") && name.length() < 80) {
                name.append(text);
                modified = true;
                check();
            }
        } else if (!loading) {
            insert(text, text.equals(" ") ? Change.OTHER : Change.TYPE);
        }
    }

    private void copy() {
        String text = selecting() ? selected() : lines.get(row) + "\n";
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
    }

    private void shortcut(KeyEvent event) {
        switch (event.shortcutKey()) {
            case 's' -> save(false);
            case 'r' -> save(true);
            case 'z' -> {
                if (event.hasShiftDown()) {
                    restore(redo, undo);
                } else {
                    restore(undo, redo);
                }
            }
            case 'y' -> restore(redo, undo);
            case 'a' -> {
                anchorRow = 0;
                anchorColumn = 0;
                row = lines.size() - 1;
                column = lines.get(row).length();
            }
            case 'c' -> copy();
            case 'x' -> {
                if (!loading) {
                    copy();
                    record(Change.OTHER);
                    if (selecting()) {
                        removeSelection();
                    } else {
                        // The whole line
                        if (lines.size() > 1) {
                            lines.remove(row);
                        } else {
                            lines.getFirst().setLength(0);
                        }
                        move(row, 0, false);
                    }
                    changed();
                }
            }
            case 'v' -> {
                if (!loading) {
                    String pasted = Minecraft.getInstance().keyboardHandler.getClipboard()
                            .replace("\r", "").replace("\t", "  ");
                    if (!pasted.isEmpty()) {
                        insert(pasted, Change.OTHER);
                    }
                }
            }
            default -> {
            }
        }
    }

    @Override
    void key(KeyEvent event) {
        if (naming) {
            if (event.key() == InputConstants.KEY_BACKSPACE && !name.isEmpty()) {
                name.setLength(name.length() - 1);
                check();
            } else if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                naming = false;
            } else if (event.hasControlDown() && event.shortcutKey() == 's') {
                naming = false;
                save(false);
            }
            return;
        }
        if (event.hasControlDown()) {
            shortcut(event);
            return;
        }
        if (loading) {
            return;
        }
        boolean shift = event.hasShiftDown();
        switch (event.key()) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
                // The new line starts as indented as this one
                String line = lines.get(row).substring(0, column);
                insert("\n" + line.substring(0, line.length() - line.stripLeading().length()), Change.OTHER);
            }
            case InputConstants.KEY_TAB -> insert("  ", Change.OTHER);
            case InputConstants.KEY_BACKSPACE -> erase(false);
            case InputConstants.KEY_DELETE -> erase(true);
            case InputConstants.KEY_LEFT -> {
                if (column > 0) {
                    move(row, column - 1, shift);
                } else if (row > 0) {
                    move(row - 1, Integer.MAX_VALUE, shift);
                }
            }
            case InputConstants.KEY_RIGHT -> {
                if (column < lines.get(row).length()) {
                    move(row, column + 1, shift);
                } else if (row < lines.size() - 1) {
                    move(row + 1, 0, shift);
                }
            }
            case InputConstants.KEY_UP -> move(row - 1, column, shift);
            case InputConstants.KEY_DOWN -> move(row + 1, column, shift);
            case InputConstants.KEY_HOME -> move(row, 0, shift);
            case InputConstants.KEY_END -> move(row, Integer.MAX_VALUE, shift);
            case InputConstants.KEY_PAGEUP -> move(row - rows(), column, shift);
            case InputConstants.KEY_PAGEDOWN -> move(row + rows(), column, shift);
            default -> {
            }
        }
    }
}
