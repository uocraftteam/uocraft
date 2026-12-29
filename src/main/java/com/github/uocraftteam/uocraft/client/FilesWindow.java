package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.VirtualFileSystem;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Browses the files of the computer in front of the player. */
final class FilesWindow extends OsWindow {
    private record Entry(boolean directory, String name, String size) {
    }

    private static final String[] ACTIONS = {"up", "new_file", "new_folder", "rename", "copy", "cut", "paste", "delete"};

    private final List<Entry> entries = new ArrayList<>();
    private final TextField name = new TextField(VirtualFileSystem.MAX_NAME_LENGTH);
    private String directory = VirtualFileSystem.HOME;
    private String error = "";
    private String selected = "";
    /** While a name is being written: what is done with it. */
    private ComputerRequest.@Nullable Op naming;
    /** The file copied or cut. */
    private String clipped = "";
    private boolean moving;
    private int scrolled;

    FilesWindow(OsScreen os) {
        super(os, Program.FILES);
        send(ComputerRequest.Op.LIST, directory, "");
    }

    @Override
    Object save() {
        return directory;
    }

    @Override
    void restore(Object state) {
        go((String) state);
    }

    private void go(String path) {
        directory = path;
        selected = "";
        scrolled = 0;
        send(ComputerRequest.Op.LIST, path, "");
    }

    @Override
    void receive(ComputerReply reply) {
        if (reply.kind() == ComputerReply.Kind.SAVED) {
            send(ComputerRequest.Op.LIST, directory, ""); // The editor may have created a file here
        }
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
        return new Area(content.x() + 2 + index % 4 * width, content.y() + 2 + index / 4 * 14, width - 2, Theme.BUTTON);
    }

    private Area list(Area content) {
        return new Area(content.x(), content.y() + 42, content.width(), content.height() - 53);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        if (naming == null) {
            for (int i = 0; i < ACTIONS.length; i++) {
                Theme.button(graphics, font, button(content, i), translate(ACTIONS[i]), mouseX, mouseY);
            }
        } else {
            graphics.fill(content.x() + 2, content.y() + 2, content.right() - 2, content.y() + 14, Theme.PANEL);
            name.draw(graphics, font, translate("name") + " ", content.x() + 4, content.y() + 4, content.width() - 8, focused);
            Theme.label(graphics, font, translate("name_hint"), content.x() + 4, content.y() + 17, content.width() - 8,
                    Theme.MUTED, mouseX, mouseY);
        }
        Theme.label(graphics, font, directory, content.x() + 4, content.y() + 31, content.width() - 8, Theme.ACCENT, mouseX, mouseY);

        Area list = list(content);
        graphics.fill(list.x(), list.y(), list.right(), list.bottom(), 0xFF171B21);
        if (entries.isEmpty()) {
            Theme.label(graphics, font, translate("empty_folder"), list.x() + 4, list.y() + 3, list.width() - 8, Theme.MUTED, mouseX, mouseY);
        }
        int visible = Math.max(1, list.height() / LINE);
        scrolled = Math.clamp(scrolled, 0, Math.max(0, entries.size() - visible));
        for (int i = scrolled; i < entries.size() && i < scrolled + visible; i++) {
            Entry entry = entries.get(i);
            int y = list.y() + (i - scrolled) * LINE;
            if (entry.name().equals(selected)) {
                graphics.fill(list.x(), y, list.right(), y + LINE, Theme.SELECTION);
            }
            Theme.label(graphics, font, entry.name() + (entry.directory() ? "/" : ""), list.x() + 4, y + 1, list.width() - 44,
                    entry.directory() ? Theme.WARNING : Theme.TEXT, mouseX, mouseY);
            Theme.text(graphics, font, entry.size(), list.right() - 4 - font.width(entry.size()), y + 1, Theme.MUTED);
        }
        String status = !error.isEmpty() ? error
                : clipped.isEmpty() ? translate("files_hint")
                : translate(moving ? "cut_file" : "copied_file", VirtualFileSystem.name(clipped));
        Theme.label(graphics, font, status, content.x() + 4, content.bottom() - 9, content.width() - 12,
                error.isEmpty() ? Theme.MUTED : Theme.BAD, mouseX, mouseY);
    }

    private String selectedPath() {
        return VirtualFileSystem.normalize(directory, selected);
    }

    private void act(String action) {
        naming = null;
        error = "";
        switch (action) {
            case "up" -> go(VirtualFileSystem.parent(directory));
            case "new_file" -> ask(ComputerRequest.Op.CREATE_FILE, "");
            case "new_folder" -> ask(ComputerRequest.Op.MAKE_DIRECTORY, "");
            case "rename" -> {
                if (!selected.isEmpty()) {
                    ask(ComputerRequest.Op.MOVE, selected);
                }
            }
            case "copy", "cut" -> {
                if (!selected.isEmpty()) {
                    clipped = selectedPath();
                    moving = action.equals("cut");
                }
            }
            case "paste" -> {
                if (!clipped.isEmpty()) {
                    send(moving ? ComputerRequest.Op.MOVE : ComputerRequest.Op.COPY, clipped,
                            VirtualFileSystem.normalize(directory, VirtualFileSystem.name(clipped)));
                    if (moving) {
                        clipped = "";
                    }
                }
            }
            case "delete" -> delete();
            default -> throw new IllegalArgumentException(action);
        }
    }

    private void ask(ComputerRequest.Op op, String initial) {
        naming = op;
        name.set(initial);
    }

    private void delete() {
        if (selected.isEmpty()) {
            return;
        }
        String path = selectedPath();
        os.dialog(translate("delete_question", selected),
                new OsScreen.Choice(translate("delete"), () -> {
                    send(ComputerRequest.Op.DELETE, path, "");
                    selected = "";
                }),
                new OsScreen.Choice(translate("cancel"), () -> {
                }));
    }

    @Override
    void click(Area content, double x, double y, boolean doubleClick) {
        if (naming != null) {
            naming = null;
        } else {
            for (int i = 0; i < ACTIONS.length; i++) {
                if (hit(button(content, i), x, y)) {
                    act(ACTIONS[i]);
                    return;
                }
            }
        }
        if (list(content).contains(x, y)) {
            int index = scrolled + (int) (y - list(content).y()) / LINE;
            if (index >= entries.size()) {
                selected = "";
                return;
            }
            Entry entry = entries.get(index);
            selected = entry.name();
            if (doubleClick) {
                if (entry.directory()) {
                    go(selectedPath());
                } else {
                    os.edit(selectedPath());
                }
            }
        }
    }

    @Override
    void key(KeyEvent event) {
        boolean control = event.hasControlDown() && !event.hasAltDown();
        if (naming != null) {
            if (event.isConfirmation()) {
                String written = name.value().strip();
                if (!written.isEmpty()) {
                    String path = VirtualFileSystem.normalize(directory, written);
                    if (naming != ComputerRequest.Op.MOVE) {
                        send(naming, path, "");
                    } else if (!written.equals(selected)) {
                        send(naming, selectedPath(), path);
                        selected = written;
                    }
                }
                naming = null;
            } else {
                name.key(event);
            }
        } else if (event.key() == InputConstants.KEY_DELETE) {
            act("delete");
        } else if (control && event.shortcutKey() == 'c') {
            act("copy");
        } else if (control && event.shortcutKey() == 'x') {
            act("cut");
        } else if (control && event.shortcutKey() == 'v') {
            act("paste");
        } else if (event.isConfirmation()) {
            entries.stream().filter(entry -> entry.name().equals(selected)).findFirst().ifPresent(entry -> {
                if (entry.directory()) {
                    go(selectedPath());
                } else {
                    os.edit(selectedPath());
                }
            });
        }
    }

    @Override
    void type(String text) {
        if (naming != null) {
            name.type(text);
        }
    }

    @Override
    void scroll(int lines) {
        scrolled += lines;
    }
}
