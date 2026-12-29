package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.os.FileSystem;
import com.github.uocraftteam.uocraft.os.OsLimits;
import com.github.uocraftteam.uocraft.os.OsRequestPayload;
import com.github.uocraftteam.uocraft.os.ServerSystem;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Browses the files of the server. What others change in the folder shows up by itself. */
final class FilesWindow extends OsWindow {
    private static final int LINE = 12;

    private record Entry(boolean directory, String permissions, String owner, String size, String name) {
    }

    private String path = "";
    private List<Entry> entries = List.of();
    private String selected = "";
    private String message = "";
    private int first;
    private int visible = 1;
    private int listTop;
    /** OsRequestPayload.MKDIR or TOUCH while typing the name of the new one, or 0. */
    private int creating;
    private boolean confirming;
    /** What Paste would bring, and whether it moves it. */
    private String clipboard = "";
    private boolean cutting;
    private final TextBuffer name = new TextBuffer(OsLimits.MAX_NAME, false);

    FilesWindow(OsScreen os) {
        super(os, "files", 74, 26, 250, 170, 190, 130);
    }

    @Override
    void reset() {
        path = os.home;
        entries = List.of();
        selected = "";
        message = "";
        creating = 0;
        clipboard = "";
        if (open) {
            list();
        }
    }

    @Override
    void opened() {
        if (path.isEmpty()) {
            path = os.home;
        }
        list();
    }

    @Override
    void changed() {
        list();
    }

    private void list() {
        os.send(OsRequestPayload.LIST, path, "", 0);
    }

    private void go(String directory) {
        path = directory;
        entries = List.of();
        selected = "";
        message = "";
        first = 0;
        confirming = false;
        list();
    }

    void listed(String directory, String data) {
        if (!directory.equals(path)) {
            return;
        }
        List<Entry> read = new ArrayList<>();
        data.lines().forEach(line -> {
            String[] f = line.split("\t", 5);
            if (f.length == 5) {
                read.add(new Entry(f[0].equals("d"), f[1], f[2], f[3], f[4]));
            }
        });
        read.sort((a, b) -> a.directory() != b.directory() ? a.directory() ? -1 : 1 : a.name().compareTo(b.name()));
        entries = read;
    }

    void failed(String directory, String why) {
        if (directory.equals(path)) {
            entries = List.of();
            message = why;
        }
    }

    void result(String error) {
        message = error;
    }

    private Entry selection() {
        return entries.stream().filter(e -> e.name().equals(selected)).findFirst().orElse(null);
    }

    private void activate(Entry entry) {
        String target = FileSystem.join(path, entry.name());
        if (entry.directory()) {
            go(target);
        } else {
            os.edit(target);
        }
    }

    private void create() {
        String typed = name.get().strip();
        if (!typed.isEmpty() && !typed.contains("/")) {
            if (creating != OsRequestPayload.MOVE) {
                os.send(creating, FileSystem.join(path, typed), "", 0);
            } else if (!typed.equals(renaming)) {
                os.send(creating, FileSystem.join(path, renaming), FileSystem.join(path, typed), 0);
            }
            selected = typed;
        }
        creating = 0;
    }

    private String renaming = "";

    private void rename() {
        Entry entry = selection();
        if (entry != null) {
            renaming = entry.name();
            ask(OsRequestPayload.MOVE);
            name.set(renaming);
        }
    }

    private void take(boolean cut) {
        Entry entry = selection();
        if (entry != null) {
            clipboard = FileSystem.join(path, entry.name());
            cutting = cut;
            message = "";
        }
    }

    private void paste() {
        if (clipboard.isEmpty()) {
            return;
        }
        String original = FileSystem.nameOf(clipboard);
        String target = original;
        // A copy next to the original needs another name
        for (int i = 2; !cutting && taken(target); i++) {
            target = original + "-" + i;
        }
        os.send(cutting ? OsRequestPayload.MOVE : OsRequestPayload.COPY, clipboard, FileSystem.join(path, target), 0);
        selected = target;
        if (cutting) {
            clipboard = "";
        }
    }

    private boolean taken(String wanted) {
        return entries.stream().anyMatch(e -> e.name().equals(wanted));
    }

    private void delete() {
        Entry entry = selection();
        if (entry == null) {
            return;
        }
        if (confirming) {
            os.send(OsRequestPayload.DELETE, FileSystem.join(path, entry.name()), "", 0);
        }
        confirming = !confirming;
    }

    private void ask(int what) {
        creating = what;
        name.set("");
        message = "";
    }

    private static Component label(String key) {
        return Component.translatable("os.uocraft.files." + key);
    }

    @Override
    void content(int x, int y, int w, int h, boolean focused) {
        flow(x + 3, y + 3, x + w - 3);
        flowButton(label("up"), () -> go(FileSystem.parentOf(path)));
        flowButton(label("home"), () -> go(os.home));
        flowButton(label("shared"), () -> go(ServerSystem.SHARED));
        flowButton(label("new_folder"), () -> ask(OsRequestPayload.MKDIR));
        flowButton(label("new_file"), () -> ask(OsRequestPayload.TOUCH));
        if (!clipboard.isEmpty()) {
            flowButton(label("paste"), this::paste);
        }
        if (selection() != null) {
            flowButton(label("rename"), this::rename);
            flowButton(label("copy"), () -> take(false));
            flowButton(label("cut"), () -> take(true));
            flowButton(label(confirming ? "confirm" : "delete"), this::delete);
        }
        fit(path, x + 4, flowY + 16, w - 8, Draw.ACCENT);

        int top = flowY + 26;
        int bottom = y + h - 13;
        listTop = top;
        g.fill(x + 2, top, x + w - 2, bottom, Draw.DEEP);
        visible = Math.max(1, (bottom - top) / LINE);
        first = Math.max(0, Math.min(first, entries.size() - visible));
        for (int i = first; i < Math.min(entries.size(), first + visible); i++) {
            Entry entry = entries.get(i);
            int row = top + (i - first) * LINE;
            boolean over = area(x + 2, row, w - 6, LINE, () -> {
                confirming = false;
                selected = entry.name();
            });
            if (entry.name().equals(selected)) {
                g.fill(x + 2, row, x + w - 6, row + LINE, Draw.ACCENT_DARK);
            } else if (over) {
                g.fill(x + 2, row, x + w - 6, row + LINE, Draw.RAISED);
            }
            icon(x + 5, row + 2, entry.directory());
            boolean wide = w >= 200;
            fit(entry.name(), x + 18, row + 2, w - (wide ? 144 : 30), Draw.INK);
            if (wide) {
                fit(entry.owner(), x + w - 122, row + 2, 54, Draw.DIM);
                Draw.mono(g, font, entry.permissions().substring(1), x + w - 64, row + 2, Draw.DIM);
            }
        }
        if (entries.isEmpty() && message.isEmpty()) {
            Draw.text(g, font, label("empty").getString(), x + 6, top + 3, Draw.DIM);
        }
        Draw.scrollbar(g, x + w - 5, top, bottom - top, entries.size(), visible, first);

        if (creating != 0) {
            Component ask = label(creating == OsRequestPayload.MKDIR ? "folder_name"
                    : creating == OsRequestPayload.MOVE ? "new_name" : "file_name");
            Draw.text(g, font, ask.getString(), x + 4, y + h - 10, Draw.WARNING);
            int at = x + 7 + font.width(ask);
            field(at, y + h - 13, x + w - 2 - at, name, focused, () -> { });
        } else {
            fit(message.isEmpty() ? label("hint").getString() : message, x + 4, y + h - 10, w - 8,
                    message.isEmpty() ? Draw.DIM : Draw.ERROR);
        }
    }

    private void icon(int x, int y, boolean directory) {
        if (directory) {
            g.fill(x, y, x + 4, y + 2, Draw.WARNING);
            g.fill(x, y + 1, x + 9, y + 8, Draw.WARNING);
        } else {
            g.fill(x + 1, y, x + 8, y + 8, Draw.INK);
            g.fill(x + 2, y + 2, x + 7, y + 3, Draw.LINE);
            g.fill(x + 2, y + 4, x + 7, y + 5, Draw.LINE);
        }
    }

    @Override
    void click(MouseButtonEvent event, boolean doubleClick) {
        String before = selected;
        double py = event.y();
        super.click(event, doubleClick);
        Entry entry = selection();
        // Only a second click on a row of the list opens it
        if (doubleClick && entry != null && selected.equals(before) && py >= listTop && py < y + height - 14) {
            activate(entry);
        }
    }

    @Override
    boolean key(KeyEvent event) {
        boolean enter = event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER;
        if (creating != 0) {
            if (enter) {
                create();
                return true;
            }
            return name.key(event);
        }
        Entry entry = selection();
        if (event.hasControlDown()) {
            switch (event.shortcutKey()) {
                case 'c' -> take(false);
                case 'x' -> take(true);
                case 'v' -> paste();
                default -> {
                    return false;
                }
            }
        } else if (enter && entry != null) {
            activate(entry);
        } else if (event.key() == InputConstants.KEY_DELETE) {
            delete();
        } else if (event.key() == InputConstants.KEY_BACKSPACE) {
            go(FileSystem.parentOf(path));
        } else if ((event.key() == InputConstants.KEY_UP || event.key() == InputConstants.KEY_DOWN) && !entries.isEmpty()) {
            int at = entry == null ? -1 : entries.indexOf(entry);
            at = Math.max(0, Math.min(entries.size() - 1, at + (event.key() == InputConstants.KEY_UP ? -1 : 1)));
            selected = entries.get(at).name();
            first = Math.max(Math.min(first, at), at - visible + 1);
            confirming = false;
        } else {
            return false;
        }
        return true;
    }

    @Override
    void type(CharacterEvent event) {
        if (creating != 0) {
            name.type(event.codepoint());
        }
    }

    @Override
    void scroll(double px, double py, int rows) {
        first = Math.max(0, first + rows);
    }
}
