package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.VirtualFileSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Util;
import com.mojang.blaze3d.platform.InputConstants;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;

/** A plain text editor. */
final class EditorWindow extends OsWindow {
    private static final int MAX_UNDO = 100;
    /** Characters typed closer than this are undone together. */
    private static final long TYPING_PAUSE = 800;

    private record State(String text, int cursor) {
    }

    private record Saved(String path, String text, String savedText) {
    }

    private final TextField path = new TextField(200);
    private final Deque<State> undo = new ArrayDeque<>();
    private final Deque<State> redo = new ArrayDeque<>();
    private String text = "";
    /** The content of the file, to know whether there is something unsaved. */
    private String savedText = "";
    private String sentText = "";
    private int cursor;
    /** The other end of the selection; equal to the cursor if there is none. */
    private int anchor;
    private boolean writingPath;
    private String status = "";
    private boolean failed;
    private int firstLine;
    private int firstPixel;
    private boolean followCursor;
    private long lastTyped;
    private @Nullable Runnable afterSaving;

    EditorWindow(OsScreen os) {
        super(os, Program.EDITOR);
        path.set(VirtualFileSystem.HOME + "/notes.txt");
    }

    boolean dirty() {
        return !text.equals(savedText);
    }

    /** Forgets the changes that are not saved. */
    void discard() {
        text = savedText;
        cursor = anchor = Math.min(cursor, text.length());
    }

    @Override
    Object save() {
        return new Saved(path.value(), text, savedText);
    }

    @Override
    void restore(Object state) {
        Saved saved = (Saved) state;
        path.set(saved.path());
        text = saved.text();
        savedText = saved.savedText();
        cursor = anchor = 0;
    }

    @Override
    String title() {
        return super.title() + (dirty() ? " *" : "");
    }

    void open(String file) {
        if (dirty()) {
            os.dialog(translate("discard_question"),
                    new OsScreen.Choice(translate("discard"), () -> {
                        discard();
                        open(file);
                    }),
                    new OsScreen.Choice(translate("cancel"), () -> {
                    }));
            return;
        }
        path.set(file);
        writingPath = false;
        send(ComputerRequest.Op.READ, file, "");
    }

    private String fullPath() {
        return VirtualFileSystem.normalize(VirtualFileSystem.HOME, path.value());
    }

    void write() {
        sentText = text;
        send(ComputerRequest.Op.WRITE, fullPath(), text);
    }

    /** Saves and, only if that works, does something else. */
    void writeThen(Runnable action) {
        afterSaving = action;
        write();
    }

    @Override
    void receive(ComputerReply reply) {
        if (reply.kind() == ComputerReply.Kind.FILE) {
            path.set(reply.title());
            boolean missing = reply.error().equals("No such file or directory");
            if (reply.error().isEmpty() || missing) {
                text = savedText = String.join("\n", reply.lines());
                cursor = anchor = 0;
                firstLine = 0;
                firstPixel = 0;
                undo.clear();
                redo.clear();
            }
            failed = !reply.error().isEmpty() && !missing;
            status = missing ? translate("new_document") : reply.error();
        } else if (reply.kind() == ComputerReply.Kind.SAVED) {
            failed = !reply.error().isEmpty();
            status = failed ? reply.error() : translate("saved");
            Runnable action = afterSaving;
            afterSaving = null;
            if (!failed) {
                savedText = sentText;
                if (action != null) {
                    action.run();
                }
            }
        }
    }

    private int openWidth() {
        return Math.min(70, font.width(translate("open")) + 10);
    }

    private int saveWidth() {
        return Math.min(70, font.width(translate("save")) + 10);
    }

    private Area pathArea(Area content) {
        return new Area(content.x() + 2, content.y() + 2, content.width() - openWidth() - saveWidth() - 8, Theme.BUTTON);
    }

    private Area openButton(Area content) {
        return new Area(content.right() - saveWidth() - openWidth() - 4, content.y() + 2, openWidth(), Theme.BUTTON);
    }

    private Area saveButton(Area content) {
        return new Area(content.right() - saveWidth() - 2, content.y() + 2, saveWidth(), Theme.BUTTON);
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

    private int from() {
        return Math.min(cursor, anchor);
    }

    private int to() {
        return Math.max(cursor, anchor);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        Area field = pathArea(content);
        graphics.fill(field.x(), field.y(), field.right(), field.bottom(), Theme.PANEL);
        graphics.outline(field.x(), field.y(), field.width(), field.height(), writingPath ? Theme.ACCENT : Theme.BORDER);
        path.draw(graphics, font, "", field.x() + 3, field.y() + 2, field.width() - 6, focused && writingPath);
        Theme.button(graphics, font, openButton(content), translate("open"), mouseX, mouseY);
        Theme.button(graphics, font, saveButton(content), translate("save"), mouseX, mouseY);

        Area body = body(content);
        graphics.fill(body.x(), body.y(), body.right(), body.bottom(), Theme.SUNKEN);
        String[] lines = text.split("\n", -1);
        int visible = Math.max(1, (body.height() - 2) / LINE);
        int cursorLine = lineNumber(cursor);
        int cursorPixel = font.width(text.substring(lineStart(cursor), cursor));
        if (followCursor) {
            firstLine = Math.clamp(firstLine, cursorLine - visible + 1, cursorLine);
            firstPixel = Math.clamp(firstPixel, Math.max(0, cursorPixel - body.width() + 10), cursorPixel);
            followCursor = false;
        }
        firstLine = Math.clamp(firstLine, 0, Math.max(0, lines.length - 1));
        graphics.enableScissor(body.x() + 1, body.y(), body.right() - 1, body.bottom());
        int start = 0;
        for (int i = 0; i < lines.length && i <= firstLine + visible; i++) {
            String line = lines[i];
            if (i >= firstLine) {
                int y = body.y() + 2 + (i - firstLine) * LINE;
                if (from() < to() && from() <= start + line.length() && to() > start) {
                    int left = font.width(line.substring(0, Math.max(0, from() - start)));
                    int right = to() > start + line.length() ? font.width(line) + 4 : font.width(line.substring(0, to() - start));
                    graphics.fill(body.x() + 3 - firstPixel + left, y - 1, body.x() + 3 - firstPixel + right, y + 9, Theme.SELECTION);
                }
                Theme.text(graphics, font, line, body.x() + 3 - firstPixel, y, Theme.TEXT);
            }
            start += line.length() + 1;
        }
        if (focused && !writingPath && Util.getMillis() / 500 % 2 == 0) {
            int x = body.x() + 3 - firstPixel + cursorPixel;
            int y = body.y() + 1 + (cursorLine - firstLine) * LINE;
            graphics.fill(x, y, x + 1, y + LINE, Theme.TEXT);
        }
        graphics.disableScissor();

        String size = text.length() + "/" + VirtualFileSystem.MAX_FILE_CHARS;
        Theme.text(graphics, font, size, content.right() - 6 - font.width(size), content.bottom() - 9, Theme.MUTED);
        Theme.label(graphics, font, status, content.x() + 4, content.bottom() - 9, content.width() - 18 - font.width(size),
                failed ? Theme.BAD : Theme.GOOD, mouseX, mouseY);
    }

    private int indexAt(Area body, double x, double y) {
        int line = Math.max(0, firstLine + (int) Math.floor((y - body.y() - 2) / LINE));
        int index = 0;
        for (int i = 0; i < line && lineEnd(index) < text.length(); i++) {
            index = lineEnd(index) + 1;
        }
        int pixel = Math.max(0, (int) (x - body.x() - 3) + firstPixel + 2);
        return index + font.plainSubstrByWidth(text.substring(index, lineEnd(index)), pixel).length();
    }

    @Override
    void click(Area content, double x, double y, boolean doubleClick) {
        if (pathArea(content).contains(x, y)) {
            writingPath = true;
        } else if (hit(openButton(content), x, y)) {
            open(fullPath());
        } else if (hit(saveButton(content), x, y)) {
            write();
        } else if (body(content).contains(x, y)) {
            writingPath = false;
            cursor = anchor = indexAt(body(content), x, y);
            if (doubleClick) {
                while (anchor > 0 && Character.isLetterOrDigit(text.charAt(anchor - 1))) {
                    anchor--;
                }
                while (cursor < text.length() && Character.isLetterOrDigit(text.charAt(cursor))) {
                    cursor++;
                }
            }
            lastTyped = 0;
        }
    }

    @Override
    void drag(Area content, double x, double y) {
        if (!writingPath) {
            cursor = indexAt(body(content), x, y);
            followCursor = true;
        }
    }

    private void remember() {
        undo.push(new State(text, cursor));
        if (undo.size() > MAX_UNDO) {
            undo.removeLast();
        }
        redo.clear();
    }

    private void restoreState(Deque<State> from, Deque<State> to) {
        if (!from.isEmpty()) {
            to.push(new State(text, cursor));
            State state = from.pop();
            text = state.text();
            cursor = anchor = state.cursor();
            status = "";
            followCursor = true;
        }
    }

    /** Puts a text in the place of the selection, which may be empty. */
    private void replace(String added, boolean typing) {
        String clean = VirtualFileSystem.clean(added);
        int room = VirtualFileSystem.MAX_FILE_CHARS - text.length() + (to() - from());
        if (clean.length() > room) {
            clean = clean.substring(0, Math.max(0, room));
        }
        if (clean.isEmpty() && from() == to()) {
            return;
        }
        long now = Util.getMillis();
        if (!typing || clean.isBlank() || from() != to() || now - lastTyped > TYPING_PAUSE) {
            remember();
        }
        lastTyped = typing ? now : 0;
        int start = from();
        text = text.substring(0, start) + clean + text.substring(to());
        cursor = anchor = start + clean.length();
        status = "";
        followCursor = true;
    }

    private int movedLines(int lines) {
        int column = cursor - lineStart(cursor);
        int index = cursor;
        for (int i = 0; i < Math.abs(lines); i++) {
            if (lines < 0 && lineStart(index) > 0) {
                index = lineStart(lineStart(index) - 1);
            } else if (lines > 0 && lineEnd(index) < text.length()) {
                index = lineEnd(index) + 1;
            }
        }
        return Math.min(lineStart(index) + column, lineEnd(index));
    }

    private void copy() {
        if (from() < to()) {
            Minecraft.getInstance().keyboardHandler.setClipboard(text.substring(from(), to()));
        }
    }

    @Override
    void key(KeyEvent event) {
        boolean control = event.hasControlDown() && !event.hasAltDown();
        int letter = control ? event.shortcutKey() : 0;
        if (letter == 's') {
            write();
        } else if (writingPath) {
            if (event.isConfirmation()) {
                open(fullPath());
            } else {
                path.key(event);
            }
        } else if (letter == 'a') {
            anchor = 0;
            cursor = text.length();
        } else if (letter == 'c') {
            copy();
        } else if (letter == 'x') {
            copy();
            replace("", false);
        } else if (letter == 'v') {
            replace(Minecraft.getInstance().keyboardHandler.getClipboard().replace("\r", ""), false);
        } else if (letter == 'z' && !event.hasShiftDown()) {
            restoreState(undo, redo);
        } else if (letter == 'y' || letter == 'z') {
            restoreState(redo, undo);
        } else if (event.isConfirmation()) {
            replace("\n", false);
        } else if (event.key() == InputConstants.KEY_BACKSPACE) {
            if (from() == to() && cursor > 0) {
                anchor = cursor - 1;
            }
            replace("", false);
        } else if (event.key() == InputConstants.KEY_DELETE) {
            if (from() == to() && cursor < text.length()) {
                anchor = cursor + 1;
            }
            replace("", false);
        } else {
            int target;
            if (event.isLeft()) {
                target = from() < to() && !event.hasShiftDown() ? from() : Math.max(0, cursor - 1);
            } else if (event.isRight()) {
                target = from() < to() && !event.hasShiftDown() ? to() : Math.min(text.length(), cursor + 1);
            } else if (event.isUp()) {
                target = movedLines(-1);
            } else if (event.isDown()) {
                target = movedLines(1);
            } else if (event.key() == InputConstants.KEY_PAGEUP) {
                target = movedLines(-8);
            } else if (event.key() == InputConstants.KEY_PAGEDOWN) {
                target = movedLines(8);
            } else if (event.key() == InputConstants.KEY_HOME) {
                target = control ? 0 : lineStart(cursor);
            } else if (event.key() == InputConstants.KEY_END) {
                target = control ? text.length() : lineEnd(cursor);
            } else {
                return;
            }
            cursor = target;
            if (!event.hasShiftDown()) {
                anchor = cursor;
            }
            lastTyped = 0;
            followCursor = true;
        }
    }

    @Override
    void type(String added) {
        if (writingPath) {
            path.type(added);
        } else {
            replace(added, true);
        }
    }

    @Override
    void scroll(int lines) {
        firstLine += lines;
    }
}
