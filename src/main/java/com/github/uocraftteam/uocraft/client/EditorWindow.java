package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.VirtualFileSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Util;
import com.mojang.blaze3d.platform.InputConstants;

/** A plain text editor. */
final class EditorWindow extends OsWindow {
    /** Room for the line numbers. */
    private static final int GUTTER = 22;

    private final TextField path = new TextField(200);
    private String text = "";
    private int cursor;
    private boolean writingPath;
    private boolean dirty;
    private String status = "";
    private boolean failed;
    private int firstLine;
    private int firstPixel;
    private boolean followCursor;
    /** Run the file once the save that is on its way is confirmed. */
    private boolean runAfterSaving;
    /** Whether closing with unsaved text has been asked for once. */
    private boolean discarding;

    EditorWindow(OsScreen os) {
        super(os, Icon.EDITOR, "editor", 290, 160);
        path.set(VirtualFileSystem.HOME + "/notes.txt");
    }

    @Override
    String title() {
        return super.title() + (dirty ? " *" : "");
    }

    void open(String file) {
        path.set(file);
        writingPath = false;
        send(ComputerRequest.Op.READ, file, "");
    }

    private void save(boolean run) {
        runAfterSaving = run;
        send(ComputerRequest.Op.WRITE, VirtualFileSystem.normalize(VirtualFileSystem.HOME, path.value()), text);
    }

    @Override
    void receive(ComputerReply reply) {
        if (reply.kind() == ComputerReply.Kind.FILE) {
            path.set(reply.title());
            boolean missing = reply.error().equals("No such file or directory");
            if (reply.error().isEmpty() || missing) {
                text = String.join("\n", reply.lines());
                cursor = 0;
                firstLine = 0;
                firstPixel = 0;
                dirty = false;
            }
            failed = !reply.error().isEmpty() && !missing;
            status = missing ? translate("new_document") : reply.error();
        } else if (reply.kind() == ComputerReply.Kind.SAVED) {
            failed = !reply.error().isEmpty();
            status = failed ? reply.error() : translate("saved");
            dirty &= failed;
            if (runAfterSaving && !failed) {
                os.terminal("sh " + reply.title());
            }
            runAfterSaving = false;
        }
    }

    private Area pathArea(Area content) {
        return new Area(content.x() + 2, content.y() + 2, content.width() - 162, Theme.BUTTON);
    }

    private Area openButton(Area content) {
        return new Area(content.right() - 158, content.y() + 2, 48, Theme.BUTTON);
    }

    private Area saveButton(Area content) {
        return new Area(content.right() - 108, content.y() + 2, 48, Theme.BUTTON);
    }

    private Area runButton(Area content) {
        return new Area(content.right() - 58, content.y() + 2, 56, Theme.BUTTON);
    }

    private Area body(Area content) {
        return new Area(content.x(), content.y() + 16, content.width(), content.height() - 27);
    }

    private int lineStart(int index) {
        return index <= 0 ? 0 : text.lastIndexOf('\n', index - 1) + 1;
    }

    private int lineEnd(int index) {
        int end = text.indexOf('\n', index);
        return end < 0 ? text.length() : end;
    }

    private int lineNumber(int index) {
        return (int) text.substring(0, index).chars().filter(c -> c == '\n').count();
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        Area field = pathArea(content);
        graphics.fill(field.x(), field.y(), field.right(), field.bottom(), Theme.PANEL);
        graphics.outline(field.x(), field.y(), field.width(), field.height(), writingPath ? Theme.ACCENT : Theme.BORDER);
        path.draw(graphics, font, "", field.x() + 3, field.y() + 2, field.width() - 6, focused && writingPath);
        Theme.button(graphics, font, openButton(content), translate("open"), openButton(content).contains(mouseX, mouseY));
        Theme.button(graphics, font, saveButton(content), translate("save"), saveButton(content).contains(mouseX, mouseY));
        Theme.button(graphics, font, runButton(content), translate("run"), runButton(content).contains(mouseX, mouseY));

        Area body = body(content);
        graphics.fill(body.x(), body.y(), body.right(), body.bottom(), 0xFF0D1014);
        String[] lines = text.split("\n", -1);
        int visible = Math.max(1, (body.height() - 2) / LINE);
        int cursorLine = lineNumber(cursor);
        int cursorPixel = font.width(text.substring(lineStart(cursor), cursor));
        if (followCursor) {
            firstLine = Math.clamp(firstLine, cursorLine - visible + 1, cursorLine);
            firstPixel = Math.clamp(firstPixel, Math.max(0, cursorPixel - body.width() + GUTTER + 10), cursorPixel);
            followCursor = false;
        }
        firstLine = Math.clamp(firstLine, 0, Math.max(0, lines.length - 1));
        graphics.fill(body.x(), body.y(), body.x() + GUTTER, body.bottom(), 0xFF171B21);
        for (int i = firstLine; i < lines.length && i < firstLine + visible; i++) {
            String number = Integer.toString(i + 1);
            Theme.text(graphics, font, number, body.x() + GUTTER - 3 - font.width(number), body.y() + 2 + (i - firstLine) * LINE, Theme.MUTED);
        }
        int left = body.x() + GUTTER + 3;
        graphics.enableScissor(left - 1, body.y(), body.right() - 1, body.bottom());
        for (int i = firstLine; i < lines.length && i <= firstLine + visible; i++) {
            Theme.text(graphics, font, lines[i], left - firstPixel, body.y() + 2 + (i - firstLine) * LINE,
                    lines[i].stripLeading().startsWith("#") ? Theme.ACCENT : Theme.TEXT);
        }
        if (focused && !writingPath && Util.getMillis() / 500 % 2 == 0) {
            int x = left - firstPixel + cursorPixel;
            int y = body.y() + 1 + (cursorLine - firstLine) * LINE;
            graphics.fill(x, y, x + 1, y + LINE, Theme.TEXT);
        }
        graphics.disableScissor();

        String size = text.length() + "/" + VirtualFileSystem.MAX_FILE_CHARS;
        Theme.text(graphics, font, size, content.right() - 4 - font.width(size), content.bottom() - 9, Theme.MUTED);
        Theme.text(graphics, font, Theme.fit(font, status, content.width() - 16 - font.width(size)),
                content.x() + 4, content.bottom() - 9, failed ? Theme.BAD : Theme.GOOD);
    }

    @Override
    void click(Area content, double x, double y, boolean doubleClick) {
        if (pathArea(content).contains(x, y)) {
            writingPath = true;
        } else if (openButton(content).contains(x, y)) {
            open(VirtualFileSystem.normalize(VirtualFileSystem.HOME, path.value()));
        } else if (saveButton(content).contains(x, y)) {
            save(false);
        } else if (runButton(content).contains(x, y)) {
            save(true);
        } else if (body(content).contains(x, y)) {
            writingPath = false;
            Area body = body(content);
            int line = firstLine + Math.max(0, (int) (y - body.y() - 2) / LINE);
            int index = 0;
            for (int i = 0; i < line && lineEnd(index) < text.length(); i++) {
                index = lineEnd(index) + 1;
            }
            int column = font.plainSubstrByWidth(text.substring(index, lineEnd(index)),
                    Math.max(0, (int) (x - body.x() - GUTTER - 3) + firstPixel + 2)).length();
            cursor = index + column;
        }
    }

    private void insert(String added) {
        String clean = VirtualFileSystem.clean(added);
        int room = VirtualFileSystem.MAX_FILE_CHARS - text.length();
        if (clean.length() > room) {
            clean = clean.substring(0, Math.max(0, room));
        }
        if (!clean.isEmpty()) {
            text = text.substring(0, cursor) + clean + text.substring(cursor);
            cursor += clean.length();
            changed();
        }
    }

    private void changed() {
        dirty = true;
        discarding = false;
        status = "";
        followCursor = true;
    }

    private void moveLines(int lines) {
        int column = cursor - lineStart(cursor);
        int index = cursor;
        for (int i = 0; i < Math.abs(lines); i++) {
            if (lines < 0 && lineStart(index) > 0) {
                index = lineStart(lineStart(index) - 1);
            } else if (lines > 0 && lineEnd(index) < text.length()) {
                index = lineEnd(index) + 1;
            }
        }
        cursor = Math.min(lineStart(index) + column, lineEnd(index));
    }

    @Override
    void key(KeyEvent event) {
        if (event.hasControlDown() && event.shortcutKey() == 's') {
            save(false);
        } else if (event.hasControlDown() && event.shortcutKey() == 'r') {
            save(true);
        } else if (writingPath) {
            if (event.isConfirmation()) {
                open(VirtualFileSystem.normalize(VirtualFileSystem.HOME, path.value()));
            } else {
                path.key(event);
            }
        } else if (event.isPaste()) {
            insert(Minecraft.getInstance().keyboardHandler.getClipboard().replace("\r", ""));
        } else if (event.isConfirmation()) {
            // The new line starts as indented as this one
            String line = text.substring(lineStart(cursor), cursor);
            insert("\n" + line.substring(0, line.length() - line.stripLeading().length()));
        } else if (event.key() == InputConstants.KEY_TAB) {
            insert("  ");
        } else if (event.key() == InputConstants.KEY_BACKSPACE && cursor > 0) {
            text = text.substring(0, cursor - 1) + text.substring(cursor);
            cursor--;
            changed();
        } else if (event.key() == InputConstants.KEY_DELETE && cursor < text.length()) {
            text = text.substring(0, cursor) + text.substring(cursor + 1);
            changed();
        } else {
            if (event.isLeft()) {
                cursor = Math.max(0, cursor - 1);
            } else if (event.isRight()) {
                cursor = Math.min(text.length(), cursor + 1);
            } else if (event.isUp()) {
                moveLines(-1);
            } else if (event.isDown()) {
                moveLines(1);
            } else if (event.key() == InputConstants.KEY_PAGEUP) {
                moveLines(-8);
            } else if (event.key() == InputConstants.KEY_PAGEDOWN) {
                moveLines(8);
            } else if (event.key() == InputConstants.KEY_HOME) {
                cursor = lineStart(cursor);
            } else if (event.key() == InputConstants.KEY_END) {
                cursor = lineEnd(cursor);
            }
            followCursor = true;
        }
    }

    @Override
    void type(String added) {
        if (writingPath) {
            path.type(added);
        } else {
            insert(added);
        }
    }

    @Override
    boolean mayClose() {
        if (!dirty || discarding) {
            return true;
        }
        discarding = true;
        os.toast(translate("discard"));
        return false;
    }

    @Override
    void scroll(int lines) {
        firstLine += lines;
    }
}
