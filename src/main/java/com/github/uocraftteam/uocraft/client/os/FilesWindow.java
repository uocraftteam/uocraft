package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.network.ComputerActionPayload;
import com.github.uocraftteam.uocraft.network.ComputerReplyPayload;
import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Browses the disk: folders, files to open in the editor, and renaming, copying, moving and deleting. */
final class FilesWindow extends Window {
    private static final int ROW = 13;

    private record Entry(String name, boolean directory) {
    }

    private final Toolbar toolbar = new Toolbar();
    private String directory = FileSystem.HOME;
    private List<Entry> entries = List.of();
    private @Nullable Entry selected;
    private int first;
    private int listTop;
    private boolean confirming;
    /** What the name being typed is for, or null if none is. */
    private ComputerActionPayload.@Nullable Action naming;
    private final StringBuilder name = new StringBuilder();
    /** The file to copy or move with "paste". */
    private @Nullable String taken;
    private boolean moving;
    private int age;

    FilesWindow(Desktop desktop) {
        super(desktop, App.FILES, 250, 152);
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
        naming = null;
        refresh();
    }

    private String join(String child) {
        return (directory.equals("/") ? "" : directory) + "/" + child;
    }

    private List<Toolbar.Button> buttons() {
        List<Toolbar.Button> buttons = new ArrayList<>();
        buttons.add(new Toolbar.Button(Draw.text("up"), () -> {
            if (!directory.equals("/")) {
                enter(FileSystem.parent(directory));
            }
        }));
        buttons.add(new Toolbar.Button(Draw.text("new_file"), () -> ask(ComputerActionPayload.Action.CREATE_FILE, "")));
        buttons.add(new Toolbar.Button(Draw.text("new_folder"), () -> ask(ComputerActionPayload.Action.MAKE_DIRECTORY, "")));
        if (selected != null) {
            Entry entry = selected;
            buttons.add(new Toolbar.Button(Draw.text("rename"), () -> ask(ComputerActionPayload.Action.MOVE, entry.name)));
            buttons.add(new Toolbar.Button(Draw.text("copy"), () -> take(entry, false)));
            buttons.add(new Toolbar.Button(Draw.text("cut"), () -> take(entry, true)));
        }
        if (taken != null) {
            buttons.add(new Toolbar.Button(Draw.text("paste"), 0xFFBFEBD9, this::paste));
        }
        if (selected != null) {
            buttons.add(new Toolbar.Button(Draw.text(confirming ? "confirm_delete" : "delete"),
                    confirming ? Draw.DANGER : Draw.LIGHT, this::delete));
        }
        return buttons;
    }

    private void ask(ComputerActionPayload.Action action, String current) {
        naming = action;
        confirming = false;
        name.setLength(0);
        name.append(current);
    }

    private void take(Entry entry, boolean move) {
        taken = join(entry.name);
        moving = move;
        confirming = false;
    }

    private void paste() {
        if (taken == null) {
            return;
        }
        String target = FileSystem.name(taken);
        // A copy next to the original gets another name
        for (int i = 2; contains(target) && !moving; i++) {
            target = i + "-" + FileSystem.name(taken);
        }
        desktop.send(moving ? ComputerActionPayload.Action.MOVE : ComputerActionPayload.Action.COPY, 0, taken, join(target));
        if (moving) {
            taken = null;
        }
    }

    private boolean contains(String child) {
        return entries.stream().anyMatch(entry -> entry.name.equals(child));
    }

    private void delete() {
        if (selected != null && confirming) {
            desktop.send(ComputerActionPayload.Action.DELETE, join(selected.name));
            selected = null;
            confirming = false;
        } else {
            confirming = selected != null;
            if (confirming) {
                desktop.warn(Draw.text("delete_warning", selected.name));
            }
        }
    }

    private int rows() {
        return Math.max(1, (contentY() + contentHeight() - listTop) / ROW);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Font font, boolean focused, int mouseX, int mouseY) {
        int left = contentX();
        int bar = toolbar.layout(font, buttons(), left, contentY(), contentWidth());
        toolbar.draw(graphics, font, mouseX, mouseY);
        int top = contentY() + bar + (naming != null ? 14 : 0);
        listTop = top;
        if (naming != null) {
            graphics.fill(left + 2, top - 14, left + contentWidth() - 2, top - 2, Draw.TITLE);
            graphics.fill(left + 3, top - 13, left + contentWidth() - 3, top - 3, 0xFFFFFFFF);
            graphics.text(font, Draw.fit(font, Draw.text("name") + " " + name + "_", contentWidth() - 8),
                    left + 5, top - 12, Draw.TEXT, false);
        }
        graphics.fill(left, top, left + contentWidth(), contentY() + contentHeight(), 0xFFFFFFFF);
        if (entries.isEmpty()) {
            graphics.text(font, Draw.text("empty_folder"), left + 6, top + 4, Draw.MUTED, false);
        }
        first = Math.clamp(first, 0, Math.max(0, entries.size() - rows()));
        for (int i = first; i < Math.min(entries.size(), first + rows() + 1); i++) {
            Entry entry = entries.get(i);
            int y = top + 1 + (i - first) * ROW;
            boolean hovered = Draw.inside(mouseX, mouseY, left, y, contentWidth(), ROW);
            if (entry.equals(selected)) {
                graphics.fill(left, y, left + contentWidth(), y + ROW, Draw.SELECTION);
            } else if (hovered) {
                graphics.fill(left, y, left + contentWidth(), y + ROW, 0xFFEAF2FB);
            }
            Draw.icon(graphics, entry.directory ? App.FILES : App.EDITOR, left + 3, y);
            String label = Draw.fit(font, entry.name, contentWidth() - 24);
            graphics.text(font, label, left + 19, y + 3, Draw.TEXT, false);
            if (hovered && !label.equals(entry.name)) {
                graphics.setTooltipForNextFrame(font, Component.literal(entry.name), mouseX, mouseY);
            }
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
        if (toolbar.click(mouseX, mouseY)) {
            return;
        }
        confirming = false;
        if (mouseY < listTop) {
            return;
        }
        naming = null;
        int index = first + (int) ((mouseY - listTop - 1) / ROW);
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

    @Override
    void scroll(double amount) {
        first -= (int) Math.signum(amount) * 2;
    }

    @Override
    void type(String text) {
        if (naming != null && text.matches("[A-Za-z0-9._+-]") && name.length() < Limits.MAX_NAME) {
            name.append(text);
        }
    }

    private void confirmName() {
        if (naming == null || name.isEmpty()) {
            naming = null;
            return;
        }
        if (naming != ComputerActionPayload.Action.MOVE) {
            desktop.send(naming, join(name.toString()));
        } else if (selected != null && !selected.name.contentEquals(name)) {
            desktop.send(naming, 0, join(selected.name), join(name.toString()));
            selected = null;
        }
        naming = null;
    }

    @Override
    void key(KeyEvent event) {
        boolean enter = event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER;
        if (naming != null) {
            if (enter) {
                confirmName();
            } else if (event.key() == InputConstants.KEY_BACKSPACE && !name.isEmpty()) {
                name.setLength(name.length() - 1);
            }
        } else if (enter && selected != null) {
            open(selected);
        } else if (event.key() == InputConstants.KEY_DELETE && selected != null) {
            delete();
        } else if (!entries.isEmpty() && (event.key() == InputConstants.KEY_UP || event.key() == InputConstants.KEY_DOWN)) {
            int index = selected == null ? -1 : entries.indexOf(selected);
            index = Math.clamp(index + (event.key() == InputConstants.KEY_UP ? -1 : 1), 0, entries.size() - 1);
            selected = entries.get(index);
            confirming = false;
            first = Math.min(first, index);
            first = Math.max(first, index - rows() + 1);
        }
    }
}
