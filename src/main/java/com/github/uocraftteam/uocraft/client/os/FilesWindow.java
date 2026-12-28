package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.network.ComputerActionPayload;
import com.github.uocraftteam.uocraft.network.ComputerReplyPayload;
import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Browses the disk: folders, files to open in the editor, and new ones. */
final class FilesWindow extends Window {
    private static final int TOOLBAR = 16;
    private static final int ROW = 13;
    private static final String[] BUTTONS = {"up", "new_file", "new_folder", "delete"};

    private record Entry(String name, boolean directory) {
    }

    private String directory = FileSystem.HOME;
    private List<Entry> entries = List.of();
    private @Nullable Entry selected;
    private int first;
    private boolean confirming;
    /** What the name being typed is for, or null if none is. */
    private ComputerActionPayload.@Nullable Action creating;
    private final StringBuilder name = new StringBuilder();
    private int age;

    FilesWindow(Desktop desktop) {
        super(desktop, App.FILES, 244, 142);
        refresh();
    }

    @Override
    String title() {
        return app.title() + " - " + directory;
    }

    private void refresh() {
        desktop.send(ComputerActionPayload.Action.LIST, directory);
    }

    @Override
    void tick() {
        // Programs may be writing files
        if (++age % 40 == 0) {
            refresh();
        }
    }

    @Override
    void reply(ComputerReplyPayload reply) {
        if (reply.kind() == ComputerReplyPayload.Kind.SAVED) {
            refresh();
        } else if (reply.kind() == ComputerReplyPayload.Kind.LISTING && reply.path().equals(directory)) {
            List<Entry> listed = new ArrayList<>();
            reply.content().lines().forEach(line -> listed.add(new Entry(line.substring(2), line.startsWith("d"))));
            listed.sort((a, b) -> a.directory != b.directory ? a.directory ? -1 : 1 : a.name.compareTo(b.name));
            entries = listed;
        } else if (reply.kind() == ComputerReplyPayload.Kind.ERROR && reply.path().equals(directory)
                && !directory.equals("/")) {
            enter(FileSystem.parent(directory)); // It was removed
        }
    }

    private void enter(String path) {
        directory = path;
        entries = List.of();
        selected = null;
        first = 0;
        confirming = false;
        refresh();
    }

    private String join(String child) {
        return (directory.equals("/") ? "" : directory) + "/" + child;
    }

    private String label(int button) {
        return Draw.text(button == 3 && confirming ? "confirm_delete" : BUTTONS[button]);
    }

    /** The buttons go on to a second row if the window is narrow. */
    private List<int[]> buttons(Font font) {
        List<int[]> places = new ArrayList<>();
        int x = contentX() + 2;
        int y = contentY() + 2;
        for (int i = 0; i < BUTTONS.length; i++) {
            int width = Draw.buttonWidth(font, label(i));
            if (x + width > contentX() + contentWidth() - 1) {
                x = contentX() + 2;
                y += 13;
            }
            places.add(new int[]{x, y, width});
            x += width + 2;
        }
        return places;
    }

    private int listTop(Font font) {
        return buttons(font).getLast()[1] + TOOLBAR - 2 + (creating != null ? 14 : 0);
    }

    private int rows(Font font) {
        return Math.max(1, (contentY() + contentHeight() - listTop(font)) / ROW);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Font font, boolean focused, int mouseX, int mouseY) {
        List<int[]> places = buttons(font);
        for (int i = 0; i < places.size(); i++) {
            int[] place = places.get(i);
            Draw.button(graphics, font, label(i), place[0], place[1],
                    Draw.inside(mouseX, mouseY, place[0], place[1], place[2], 12),
                    i == 3 && confirming ? Draw.DANGER : Draw.LIGHT);
        }
        int left = contentX();
        int top = listTop(font);
        if (creating != null) {
            graphics.fill(left + 2, top - 14, left + contentWidth() - 2, top - 2, Draw.TITLE);
            graphics.fill(left + 3, top - 13, left + contentWidth() - 3, top - 3, 0xFFFFFFFF);
            graphics.text(font, Draw.text("name") + " " + name + "_", left + 5, top - 12, Draw.TEXT, false);
        }
        graphics.fill(left, top, left + contentWidth(), contentY() + contentHeight(), 0xFFFFFFFF);
        if (entries.isEmpty()) {
            graphics.text(font, Draw.text("empty_folder"), left + 6, top + 4, Draw.MUTED, false);
        }
        first = Math.clamp(first, 0, Math.max(0, entries.size() - rows(font)));
        for (int i = first; i < Math.min(entries.size(), first + rows(font) + 1); i++) {
            Entry entry = entries.get(i);
            int y = top + 1 + (i - first) * ROW;
            if (entry.equals(selected)) {
                graphics.fill(left, y, left + contentWidth(), y + ROW, Draw.SELECTION);
            } else if (Draw.inside(mouseX, mouseY, left, y, contentWidth(), ROW)) {
                graphics.fill(left, y, left + contentWidth(), y + ROW, 0xFFEAF2FB);
            }
            if (entry.directory) {
                Draw.icon(graphics, App.FILES, left + 3, y);
            } else {
                Draw.icon(graphics, App.EDITOR, left + 3, y);
            }
            graphics.text(font, Draw.fit(font, entry.name, contentWidth() - 24), left + 19, y + 3, Draw.TEXT, false);
        }
    }

    private void open(Entry entry) {
        if (entry.directory) {
            enter(join(entry.name));
        } else {
            desktop.edit(join(entry.name));
        }
    }

    @Override
    void click(Font font, double mouseX, double mouseY, boolean doubleClick) {
        List<int[]> places = buttons(font);
        for (int i = 0; i < places.size(); i++) {
            int[] place = places.get(i);
            if (Draw.inside(mouseX, mouseY, place[0], place[1], place[2], 12)) {
                press(i);
                return;
            }
        }
        confirming = false;
        int top = listTop(font);
        if (mouseY < top) {
            return;
        }
        int index = first + (int) ((mouseY - top - 1) / ROW);
        if (index < 0 || index >= entries.size()) {
            selected = null;
            return;
        }
        Entry entry = entries.get(index);
        // A click selects and another one on the same opens
        if (entry.equals(selected)) {
            open(entry);
        } else {
            selected = entry;
        }
    }

    private void press(int button) {
        if (button != 3) {
            confirming = false;
        }
        switch (button) {
            case 0 -> {
                if (!directory.equals("/")) {
                    enter(FileSystem.parent(directory));
                }
            }
            case 1, 2 -> {
                creating = button == 1 ? ComputerActionPayload.Action.CREATE_FILE : ComputerActionPayload.Action.MAKE_DIRECTORY;
                name.setLength(0);
            }
            default -> {
                if (selected != null && confirming) {
                    desktop.send(ComputerActionPayload.Action.DELETE, join(selected.name));
                    selected = null;
                    confirming = false;
                } else {
                    confirming = selected != null;
                }
            }
        }
    }

    @Override
    void scroll(double amount) {
        first -= (int) Math.signum(amount) * 2;
    }

    @Override
    void type(String text) {
        if (creating != null && text.matches("[A-Za-z0-9._+-]") && name.length() < Limits.MAX_NAME) {
            name.append(text);
        }
    }

    @Override
    void key(KeyEvent event) {
        boolean enter = event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER;
        if (creating != null) {
            if (enter) {
                if (!name.isEmpty()) {
                    desktop.send(creating, join(name.toString()));
                }
                creating = null;
            } else if (event.key() == InputConstants.KEY_BACKSPACE && !name.isEmpty()) {
                name.setLength(name.length() - 1);
            }
        } else if (enter && selected != null) {
            open(selected);
        } else if (!entries.isEmpty() && (event.key() == InputConstants.KEY_UP || event.key() == InputConstants.KEY_DOWN)) {
            int index = selected == null ? -1 : entries.indexOf(selected);
            index = Math.clamp(index + (event.key() == InputConstants.KEY_UP ? -1 : 1), 0, entries.size() - 1);
            selected = entries.get(index);
            first = Math.min(first, index);
            first = Math.max(first, index - 5);
        }
    }
}
