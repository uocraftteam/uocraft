package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.os.FileSystem;
import com.github.uocraftteam.uocraft.os.OsLimits;
import com.github.uocraftteam.uocraft.os.OsRequestPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** A text editor that notices when someone else touches the file it has open. */
final class EditorWindow extends OsWindow {
    private enum Warning { NONE, CHANGED, DELETED, UNSAVED }

    private String path = "";
    /** Revision the text was read at; 0 for a file not saved yet. */
    private long revision;
    private boolean writable;
    private boolean loaded;
    private Warning warning = Warning.NONE;
    private String message = "";
    private int messageColor = Draw.DIM;
    private String sent = "";
    /** The file asked for while there were unsaved changes. */
    private String waiting = "";
    /** The window was asked to close with unsaved changes. */
    private boolean closing;
    private final TextBuffer text = new TextBuffer(OsLimits.MAX_FILE_CHARS, true);
    private final TextBuffer name = new TextBuffer(OsLimits.MAX_PATH, false);

    EditorWindow(OsScreen os) {
        super(os, "editor", 100, 18, 260, 180, 200, 120);
    }

    boolean dirty() {
        return loaded && text.changed;
    }

    @Override
    String titleText() {
        return path.isEmpty() ? title.getString() : FileSystem.nameOf(path) + (dirty() ? " *" : "") + " - " + title.getString();
    }

    @Override
    void reset() {
        path = "";
        loaded = false;
        warning = Warning.NONE;
        message = "";
        text.set("");
        name.set("");
    }

    void open(String file) {
        if (file.equals(path) && loaded) {
            return;
        }
        if (dirty()) {
            closing = false;
            waiting = file;
            warning = Warning.UNSAVED;
            return;
        }
        path = file;
        loaded = false;
        warning = Warning.NONE;
        message = "";
        text.set("");
        os.send(OsRequestPayload.READ, path, "", 0);
    }

    private void reload() {
        warning = Warning.NONE;
        text.changed = false;
        os.send(OsRequestPayload.READ, path, "", 0);
    }

    private void save(boolean force) {
        if (loaded && writable) {
            sent = text.get();
            os.send(OsRequestPayload.SAVE, path, sent, force || warning == Warning.DELETED ? -1 : revision);
        }
    }

    void received(String file, String content, long at, boolean canWrite) {
        if (!file.equals(path)) {
            return;
        }
        if (loaded && text.changed) {
            warning = Warning.CHANGED;
            return;
        }
        if (loaded) {
            text.reload(content.replace("\t", "    "));
            say("reloaded", Draw.WARNING);
        } else {
            text.set(content.replace("\t", "    "));
        }
        revision = at;
        writable = canWrite;
        loaded = true;
        warning = Warning.NONE;
        if (!canWrite) {
            say("read_only", Draw.WARNING);
        }
    }

    void failed(String file, String why) {
        if (!file.equals(path)) {
            return;
        }
        if (!loaded && why.equals("No such file or directory")) {
            revision = 0;
            writable = true;
            loaded = true;
            text.set("");
            say("new", Draw.DIM);
        } else {
            message = why;
            messageColor = Draw.ERROR;
            if (!loaded) {
                path = "";
            }
        }
    }

    void saved(String file, long at) {
        if (file.equals(path)) {
            revision = at;
            text.changed = !text.get().equals(sent);
            warning = Warning.NONE;
            say("saved", Draw.ACCENT);
        }
    }

    void conflict(String file, long current) {
        if (file.equals(path)) {
            warning = current == 0 ? Warning.DELETED : Warning.CHANGED;
        }
    }

    void stat(String file, long current) {
        if (!file.equals(path) || !loaded || current == revision) {
            return;
        }
        if (current == 0) {
            warning = Warning.DELETED;
        } else if (text.changed) {
            warning = Warning.CHANGED;
        } else {
            os.send(OsRequestPayload.READ, path, "", 0);
        }
    }

    @Override
    void changed() {
        if (loaded) {
            os.send(OsRequestPayload.STAT, path, "", 0);
        }
    }

    private void say(String key, int color) {
        message = label(key).getString();
        messageColor = color;
    }

    private static Component label(String key) {
        return Component.translatable("os.uocraft.editor." + key);
    }

    private void openTyped() {
        String typed = name.get().strip();
        if (!typed.isEmpty()) {
            String full = typed.equals("~") || typed.startsWith("~/") ? os.home + typed.substring(1) : typed;
            open(FileSystem.absolute(os.home, full));
        }
    }

    private void close() {
        path = "";
        loaded = false;
        text.set("");
        warning = Warning.NONE;
        message = "";
    }

    @Override
    boolean requestClose() {
        if (dirty()) {
            closing = true;
            waiting = "";
            warning = Warning.UNSAVED;
            return false;
        }
        return true;
    }

    @Override
    void content(int x, int y, int w, int h, boolean focused) {
        if (path.isEmpty()) {
            Draw.text(g, font, label("ask").getString(), x + 6, y + 8, Draw.INK);
            field(x + 6, y + 20, w - 12, name, focused, () -> { });
            button(x + 6, y + 38, label("open"), this::openTyped);
            fit(message, x + 6, y + 56, w - 12, messageColor);
            return;
        }
        int bx = x + 3;
        if (writable) {
            bx += button(bx, y + 3, label("save"), () -> save(false)) + 2;
        }
        bx += button(bx, y + 3, label("close"), () -> {
            if (dirty() && warning != Warning.UNSAVED) {
                waiting = "";
                closing = false;
                warning = Warning.UNSAVED;
            } else {
                close();
            }
        }) + 6;
        fit(os.shortPath(path), bx, y + 5, x + w - 4 - bx, Draw.DIM);

        int top = y + 18;
        if (warning != Warning.NONE) {
            g.fill(x + 2, top, x + w - 2, top + 26, 0xFF4A3B12);
            String key = warning == Warning.UNSAVED ? "unsaved" : warning == Warning.DELETED ? "deleted" : "changed";
            fit(label(key).getString(), x + 5, top + 3, w - 10, Draw.WARNING);
            int at = x + 5;
            if (warning == Warning.CHANGED) {
                at += button(at, top + 13, label("reload"), this::reload) + 3;
                button(at, top + 13, label("overwrite"), () -> save(true));
            } else if (warning == Warning.DELETED) {
                button(at, top + 13, label("save_again"), () -> save(true));
            } else {
                at += button(at, top + 13, label("discard"), () -> {
                    String next = waiting;
                    close();
                    if (closing) {
                        os.closeWindow(this);
                    } else if (!next.isEmpty()) {
                        open(next);
                    }
                }) + 3;
                button(at, top + 13, label("keep"), () -> warning = Warning.NONE);
            }
            top += 29;
        }
        int bottom = y + h - 12;
        g.fill(x + 2, top, x + w - 2, bottom, Draw.DEEP);
        area(x + 2, top, w - 4, bottom - top, () -> { });
        if (loaded) {
            text.render(g, font, x + 5, top + 2, w - 10, bottom - top - 3, focused, Draw.INK);
        }
        String size = text.get().length() + "/" + OsLimits.MAX_FILE_CHARS;
        Draw.text(g, font, size, x + w - 4 - font.width(size), y + h - 10, Draw.DIM);
        fit(message, x + 4, y + h - 10, w - 14 - font.width(size), messageColor);
    }

    /** Whether the last click was in the text, so that dragging selects. */
    private boolean selecting;

    @Override
    void click(MouseButtonEvent event, boolean doubleClick) {
        int top = y + TITLE + 18 + (warning != Warning.NONE ? 29 : 0);
        selecting = loaded && !path.isEmpty() && event.y() >= top && event.y() < y + height - 13;
        super.click(event, doubleClick);
        if (selecting) {
            text.click(event.x(), event.y() - 2, event.hasShiftDown());
        }
    }

    @Override
    void drag(double px, double py) {
        if (selecting) {
            text.drag(px, py - 2);
        }
    }

    @Override
    boolean key(KeyEvent event) {
        if (event.hasControlDown() && event.shortcutKey() == 's') {
            save(false);
            return true;
        }
        if (path.isEmpty()) {
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                openTyped();
                return true;
            }
            return name.key(event);
        }
        if (!loaded) {
            return false;
        }
        boolean moving = event.key() == InputConstants.KEY_UP || event.key() == InputConstants.KEY_DOWN
                || event.key() == InputConstants.KEY_LEFT || event.key() == InputConstants.KEY_RIGHT
                || event.hasControlDown() && (event.shortcutKey() == 'a' || event.shortcutKey() == 'c');
        if (!writable && !moving) {
            return false;
        }
        boolean handled = text.key(event);
        if (text.changed) {
            message = "";
        }
        return handled;
    }

    @Override
    void type(CharacterEvent event) {
        if (path.isEmpty()) {
            name.type(event.codepoint());
        } else if (loaded && writable) {
            text.type(event.codepoint());
            message = "";
        }
    }

    @Override
    void scroll(double px, double py, int rows) {
        text.scroll(rows);
    }
}
