package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.network.ComputerActionPayload;
import com.github.uocraftteam.uocraft.network.ComputerReplyPayload;
import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A text editor with line numbers, which saves and runs scripts. */
final class EditorWindow extends Window {
    private static final int TOOLBAR = 16;
    private static final int STATUS = 11;
    private static final int GUTTER = 3 * Draw.CELL + 4;

    /** The name field: an absolute path, or one relative to the home directory. */
    private final StringBuilder name = new StringBuilder();
    private final List<StringBuilder> lines = new ArrayList<>();
    private int row;
    private int column;
    private int firstRow;
    private int firstColumn;
    private boolean naming;
    private boolean modified;
    private boolean loading;
    private boolean followCursor;
    /** Whether closing with unsaved text has been asked for once. */
    private boolean discarding;
    /** Run once the save that is on its way is confirmed. */
    private boolean runAfterSaving;

    EditorWindow(Desktop desktop, @Nullable String path) {
        super(desktop, App.EDITOR, 262, 160);
        if (path == null) {
            naming = true;
            setText("#!/bin/sh\n");
            row = 1;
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

    private void setText(String text) {
        lines.clear();
        Arrays.stream(text.split("\n", -1)).forEach(line -> lines.add(new StringBuilder(line)));
        // The last line break does not make an empty line on screen
        if (lines.size() > 1 && lines.getLast().isEmpty()) {
            lines.removeLast();
        }
        if (text.equals("#!/bin/sh\n")) {
            lines.add(new StringBuilder());
        }
        row = Math.min(row, lines.size() - 1);
        column = 0;
    }

    private String text() {
        StringBuilder text = new StringBuilder();
        lines.forEach(line -> text.append(line).append('\n'));
        return text.toString();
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
        } else if (reply.kind() == ComputerReplyPayload.Kind.SAVED) {
            modified = false;
            if (runAfterSaving) {
                runAfterSaving = false;
                desktop.send(ComputerActionPayload.Action.RUN, path());
            }
        }
    }

    private int rows() {
        return Math.max(1, (contentHeight() - TOOLBAR - STATUS) / Draw.LINE);
    }

    private int columns() {
        return Math.max(1, (contentWidth() - GUTTER - 6) / Draw.CELL);
    }

    private int saveX() {
        return contentX() + 2;
    }

    private int runX(Font font) {
        return saveX() + Draw.buttonWidth(font, Draw.text("save")) + 2;
    }

    private int nameX(Font font) {
        return runX(font) + Draw.buttonWidth(font, Draw.text("run")) + 4;
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Font font, boolean focused, int mouseX, int mouseY) {
        int left = contentX();
        int top = contentY();
        String save = Draw.text("save");
        String run = Draw.text("run");
        Draw.button(graphics, font, save, saveX(), top + 2,
                Draw.inside(mouseX, mouseY, saveX(), top + 2, Draw.buttonWidth(font, save), 12), Draw.LIGHT);
        Draw.button(graphics, font, run, runX(font), top + 2,
                Draw.inside(mouseX, mouseY, runX(font), top + 2, Draw.buttonWidth(font, run), 12), 0xFFBFEBD9);

        int field = nameX(font);
        int fieldEnd = left + contentWidth() - 2;
        graphics.fill(field, top + 2, fieldEnd, top + 14, naming ? Draw.TITLE : 0xFFB4BAC6);
        graphics.fill(field + 1, top + 3, fieldEnd - 1, top + 13, 0xFFFFFFFF);
        String shown = name.toString();
        if (font.width(shown) > fieldEnd - field - 12) {
            while (font.width("..." + shown) > fieldEnd - field - 12) {
                shown = shown.substring(1);
            }
            shown = "..." + shown;
        }
        if (name.isEmpty() && !naming) {
            graphics.text(font, Draw.text("name"), field + 3, top + 4, Draw.MUTED, false);
        } else {
            graphics.text(font, shown + (naming && focused && Util.getMillis() / 500 % 2 == 0 ? "_" : ""), field + 3, top + 4, Draw.TEXT, false);
        }

        int textTop = top + TOOLBAR;
        int textBottom = top + contentHeight() - STATUS;
        graphics.fill(left, textTop, left + contentWidth(), textBottom, 0xFFFFFFFF);
        graphics.fill(left, textTop, left + GUTTER, textBottom, 0xFFDADEE6);

        if (followCursor) {
            followCursor = false;
            firstRow = Math.clamp(firstRow, Math.max(0, row - rows() + 1), row);
            firstColumn = Math.clamp(firstColumn, Math.max(0, column - columns() + 1), column);
        }
        firstRow = Math.clamp(firstRow, 0, Math.max(0, lines.size() - 1));
        for (int i = firstRow; i < Math.min(lines.size(), firstRow + rows()); i++) {
            int y = textTop + 1 + (i - firstRow) * Draw.LINE;
            if (i == row && !naming) {
                graphics.fill(left + GUTTER, y - 1, left + contentWidth(), y + 8, 0xFFEAF2FB);
            }
            String number = Integer.toString(i + 1);
            Draw.mono(graphics, font, number, left + GUTTER - 2 - number.length() * Draw.CELL, y, Draw.MUTED);
            String line = lines.get(i).toString();
            if (line.length() > firstColumn) {
                String visible = line.substring(firstColumn, Math.min(line.length(), firstColumn + columns() + 1));
                Draw.mono(graphics, font, visible, left + GUTTER + 3, y, line.stripLeading().startsWith("#") ? 0xFF3C8A5A : Draw.TEXT);
            }
            if (i == row && focused && !naming && Util.getMillis() / 500 % 2 == 0 && column >= firstColumn) {
                int x = left + GUTTER + 3 + (column - firstColumn) * Draw.CELL;
                graphics.fill(x - 1, y - 1, x, y + 8, Draw.TEXT);
            }
        }

        String status = loading ? "..." : Draw.text(modified ? "unsaved" : "saved") + "  " + (row + 1) + ":" + (column + 1);
        graphics.text(font, status, left + 3, textBottom + 2, modified ? Draw.DANGER : Draw.MUTED, false);
        String hint = Draw.text("save_hint");
        if (font.width(status) + font.width(hint) + 12 < contentWidth()) {
            graphics.text(font, hint, left + contentWidth() - font.width(hint) - 3, textBottom + 2, Draw.MUTED, false);
        }
    }

    @Override
    void click(Font font, double mouseX, double mouseY, boolean doubleClick) {
        int top = contentY();
        if (mouseY < top + TOOLBAR) {
            if (mouseX < runX(font)) {
                save(false);
            } else if (mouseX < nameX(font)) {
                save(true);
            } else {
                naming = true;
            }
            return;
        }
        naming = false;
        row = Math.clamp(firstRow + (int) ((mouseY - top - TOOLBAR - 1) / Draw.LINE), 0, lines.size() - 1);
        column = Math.clamp(firstColumn + (int) Math.round((mouseX - contentX() - GUTTER - 3) / Draw.CELL), 0, lines.get(row).length());
    }

    @Override
    void scroll(double amount) {
        firstRow = Math.clamp(firstRow - (int) Math.signum(amount) * 3, 0, Math.max(0, lines.size() - 1));
    }

    private int length() {
        return lines.stream().mapToInt(line -> line.length() + 1).sum();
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

    private void changed() {
        discarding = false;
        modified = true;
        followCursor = true;
    }

    private void insert(String text) {
        if (length() + text.length() > Limits.MAX_FILE_SIZE) {
            return;
        }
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

    @Override
    void type(String text) {
        if (naming) {
            if (text.matches("[A-Za-z0-9._+/-]") && name.length() < 80) {
                name.append(text);
                modified = true;
            }
        } else if (!loading) {
            insert(text);
        }
    }

    private void backspace() {
        if (column > 0) {
            lines.get(row).deleteCharAt(--column);
        } else if (row > 0) {
            StringBuilder line = lines.remove(row--);
            column = lines.get(row).length();
            lines.get(row).append(line);
        } else {
            return;
        }
        changed();
    }

    private void move(int rowDelta, int newColumn) {
        row = Math.clamp(row + rowDelta, 0, lines.size() - 1);
        column = Math.clamp(newColumn, 0, lines.get(row).length());
        followCursor = true;
    }

    @Override
    void key(KeyEvent event) {
        if (event.hasControlDown()) {
            switch (event.shortcutKey()) {
                case 's' -> save(false);
                case 'r' -> save(true);
                case 'v' -> {
                    if (!naming && !loading) {
                        insert(Minecraft.getInstance().keyboardHandler.getClipboard().replace("\r", "").replace("\t", "  "));
                    }
                }
                case 'c' -> Minecraft.getInstance().keyboardHandler.setClipboard(lines.get(row).toString());
                case 'x' -> {
                    Minecraft.getInstance().keyboardHandler.setClipboard(lines.get(row).toString());
                    if (lines.size() > 1) {
                        lines.remove(row);
                    } else {
                        lines.getFirst().setLength(0);
                    }
                    move(0, 0);
                    changed();
                }
                default -> {
                }
            }
            return;
        }
        if (naming) {
            if (event.key() == InputConstants.KEY_BACKSPACE && !name.isEmpty()) {
                name.setLength(name.length() - 1);
            } else if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                naming = false;
            }
            return;
        }
        if (loading) {
            return;
        }
        switch (event.key()) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
                // The new line starts as indented as this one
                String line = lines.get(row).substring(0, column);
                insert("\n" + line.substring(0, line.length() - line.stripLeading().length()));
            }
            case InputConstants.KEY_TAB -> insert("  ");
            case InputConstants.KEY_BACKSPACE -> backspace();
            case InputConstants.KEY_DELETE -> {
                if (column < lines.get(row).length() || row < lines.size() - 1) {
                    if (column < lines.get(row).length()) {
                        column++;
                    } else {
                        row++;
                        column = 0;
                    }
                    backspace();
                }
            }
            case InputConstants.KEY_LEFT -> {
                if (column > 0) {
                    move(0, column - 1);
                } else if (row > 0) {
                    move(-1, Integer.MAX_VALUE);
                }
            }
            case InputConstants.KEY_RIGHT -> {
                if (column < lines.get(row).length()) {
                    move(0, column + 1);
                } else if (row < lines.size() - 1) {
                    move(1, 0);
                }
            }
            case InputConstants.KEY_UP -> move(-1, column);
            case InputConstants.KEY_DOWN -> move(1, column);
            case InputConstants.KEY_HOME -> move(0, 0);
            case InputConstants.KEY_END -> move(0, Integer.MAX_VALUE);
            case InputConstants.KEY_PAGEUP -> move(-rows(), column);
            case InputConstants.KEY_PAGEDOWN -> move(rows(), column);
            default -> {
            }
        }
    }
}
