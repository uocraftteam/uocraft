package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.VirtualFileSystem;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/** Browses the files of the computer in front of the player. */
final class FilesWindow extends OsWindow {
    private record Entry(boolean directory, String name, String size) {
    }

    private final List<Entry> entries = new ArrayList<>();
    private final TextField newName = new TextField(VirtualFileSystem.MAX_NAME_LENGTH);
    private String directory = VirtualFileSystem.HOME;
    private String error = "";
    private String selected = "";
    /** While a name is being written: what will be created with it. */
    private ComputerRequest.Op creating;
    private boolean confirmingDelete;
    private int scrolled;

    FilesWindow(OsScreen os) {
        super(os, Icon.FILES, "files", 220, 140);
        send(ComputerRequest.Op.LIST, directory, "");
    }

    private void go(String path) {
        directory = path;
        selected = "";
        scrolled = 0;
        send(ComputerRequest.Op.LIST, path, "");
    }

    @Override
    void receive(ComputerReply reply) {
        if (reply.kind() != ComputerReply.Kind.LISTING) {
            return;
        }
        directory = reply.title();
        error = reply.error();
        entries.clear();
        for (String line : reply.lines()) {
            String[] parts = line.split("\t", -1);
            entries.add(new Entry(parts[0].equals("d"), parts[1], parts.length > 2 ? parts[2] : ""));
        }
        entries.sort(java.util.Comparator.comparing((Entry entry) -> !entry.directory()).thenComparing(Entry::name));
    }

    private Area button(Area content, int index) {
        int width = (content.width() - 4) / 4;
        return new Area(content.x() + 2 + index * width, content.y() + 2, width - 2, Theme.BUTTON);
    }

    private Area list(Area content) {
        return new Area(content.x(), content.y() + 28, content.width(), content.height() - 39);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        if (creating == null) {
            String[] labels = {translate("up"), translate("new_file"), translate("new_folder"),
                    translate(confirmingDelete ? "confirm" : "delete")};
            for (int i = 0; i < labels.length; i++) {
                Area area = button(content, i);
                Theme.button(graphics, font, area, labels[i], area.contains(mouseX, mouseY));
            }
        } else {
            graphics.fill(content.x() + 2, content.y() + 2, content.right() - 2, content.y() + 14, Theme.PANEL);
            newName.draw(graphics, font, translate("name") + " ", content.x() + 4, content.y() + 4, content.width() - 8, focused);
        }
        Theme.text(graphics, font, Theme.fit(font, directory, content.width() - 8), content.x() + 4, content.y() + 17, Theme.ACCENT);

        Area list = list(content);
        graphics.fill(list.x(), list.y(), list.right(), list.bottom(), 0xFF171B21);
        if (entries.isEmpty()) {
            Theme.text(graphics, font, translate("empty_folder"), list.x() + 4, list.y() + 3, Theme.MUTED);
        }
        int visible = Math.max(1, list.height() / LINE);
        scrolled = Math.clamp(scrolled, 0, Math.max(0, entries.size() - visible));
        for (int i = scrolled; i < entries.size() && i < scrolled + visible; i++) {
            Entry entry = entries.get(i);
            int y = list.y() + (i - scrolled) * LINE;
            if (entry.name().equals(selected)) {
                graphics.fill(list.x(), y, list.right(), y + LINE, Theme.SELECTION);
            }
            int color = entry.directory() ? Theme.WARNING : Theme.TEXT;
            Theme.text(graphics, font, Theme.fit(font, entry.name() + (entry.directory() ? "/" : ""), list.width() - 44),
                    list.x() + 4, y + 1, color);
            Theme.text(graphics, font, entry.size(), list.right() - 4 - font.width(entry.size()), y + 1, Theme.MUTED);
        }
        Theme.text(graphics, font, Theme.fit(font, error.isEmpty() ? translate("files_hint") : error, content.width() - 8),
                content.x() + 4, content.bottom() - 9, error.isEmpty() ? Theme.MUTED : Theme.BAD);
    }

    @Override
    void click(Area content, double x, double y, boolean doubleClick) {
        boolean confirmed = confirmingDelete;
        confirmingDelete = false;
        creating = null;
        if (button(content, 0).contains(x, y)) {
            go(VirtualFileSystem.parent(directory));
        } else if (button(content, 1).contains(x, y)) {
            creating = ComputerRequest.Op.CREATE_FILE;
            newName.set("");
        } else if (button(content, 2).contains(x, y)) {
            creating = ComputerRequest.Op.MAKE_DIRECTORY;
            newName.set("");
        } else if (button(content, 3).contains(x, y) && !selected.isEmpty()) {
            if (confirmed) {
                send(ComputerRequest.Op.DELETE, VirtualFileSystem.normalize(directory, selected), "");
                selected = "";
            } else {
                confirmingDelete = true;
            }
        } else if (list(content).contains(x, y)) {
            int index = scrolled + (int) (y - list(content).y()) / LINE;
            if (index >= entries.size()) {
                selected = "";
                return;
            }
            Entry entry = entries.get(index);
            selected = entry.name();
            if (doubleClick) {
                String path = VirtualFileSystem.normalize(directory, entry.name());
                if (entry.directory()) {
                    go(path);
                } else {
                    os.edit(path);
                }
            }
        }
    }

    @Override
    void key(KeyEvent event) {
        if (creating == null) {
            return;
        }
        if (event.isConfirmation()) {
            if (!newName.value().isBlank()) {
                send(creating, VirtualFileSystem.normalize(directory, newName.value().strip()), "");
            }
            creating = null;
        } else {
            newName.key(event);
        }
    }

    @Override
    void type(String text) {
        if (creating != null) {
            newName.type(text);
        }
    }

    @Override
    void scroll(int lines) {
        scrolled += lines;
    }
}
