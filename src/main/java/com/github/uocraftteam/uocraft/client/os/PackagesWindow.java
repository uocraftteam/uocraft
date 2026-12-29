package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.network.ComputerActionPayload;
import com.github.uocraftteam.uocraft.network.ComputerReplyPayload;
import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.command.PackageCommands;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The library of programs of the server: install them, publish one, remove ours. */
final class PackagesWindow extends Window {
    private static final int ROW = 13;
    private static final int FOOTER = 22;

    private record Program(String name, String author, String version, boolean mine, String description) {
    }

    private final Toolbar toolbar = new Toolbar();
    private List<Program> programs = List.of();
    private @Nullable String selected;
    private int first;
    private int listTop;
    private boolean confirming;
    /** The script being published: null while not publishing, then its name and the description are typed. */
    private @Nullable StringBuilder script;
    private @Nullable StringBuilder description;
    private int age;

    PackagesWindow(Desktop desktop) {
        super(desktop, App.PACKAGES, 250, 156);
        refresh();
    }

    private void refresh() {
        if (desktop.state().online()) {
            desktop.send(ComputerActionPayload.Action.PACKAGES);
        }
    }

    @Override
    void tick() {
        // Others publish from their computers
        if (++age % 60 == 0) {
            refresh();
        }
    }

    @Override
    void reply(ComputerReplyPayload reply) {
        if (reply.kind() == ComputerReplyPayload.Kind.PACKAGES) {
            programs = reply.content().lines()
                    .map(line -> line.split("\t", 5))
                    .filter(parts -> parts.length == 5)
                    .map(parts -> new Program(parts[0], parts[1], parts[2], parts[3].equals("1"), parts[4]))
                    .toList();
        } else if (reply.kind() == ComputerReplyPayload.Kind.SAVED && reply.path().startsWith(PackageCommands.BIN + "/")) {
            desktop.tell(Draw.text("installed", FileSystem.name(reply.path())));
        }
    }

    private @Nullable Program selected() {
        return programs.stream().filter(program -> program.name.equals(selected)).findFirst().orElse(null);
    }

    private List<Toolbar.Button> buttons() {
        List<Toolbar.Button> buttons = new ArrayList<>();
        Program program = selected();
        if (program != null) {
            buttons.add(new Toolbar.Button(Draw.text("install"), 0xFFBFEBD9,
                    () -> desktop.send(ComputerActionPayload.Action.INSTALL, program.name)));
        }
        buttons.add(new Toolbar.Button(Draw.text("publish"), () -> {
            script = new StringBuilder();
            description = null;
        }));
        if (program != null && program.mine) {
            buttons.add(new Toolbar.Button(Draw.text(confirming ? "confirm_delete" : "remove"),
                    confirming ? Draw.DANGER : Draw.LIGHT, () -> {
                if (confirming) {
                    desktop.send(ComputerActionPayload.Action.UNPUBLISH, program.name);
                    selected = null;
                }
                confirming = !confirming;
            }));
        }
        return buttons;
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Font font, boolean focused, int mouseX, int mouseY) {
        int left = contentX();
        int bar = toolbar.layout(font, buttons(), left, contentY(), contentWidth());
        toolbar.draw(graphics, font, mouseX, mouseY);
        listTop = contentY() + bar;
        int bottom = contentY() + contentHeight() - FOOTER;
        graphics.fill(left, listTop, left + contentWidth(), bottom, 0xFFFFFFFF);
        boolean online = desktop.state().online();
        if (!online || programs.isEmpty()) {
            graphics.text(font, Draw.fit(font, Draw.text(online ? "no_programs" : "no_network"), contentWidth() - 8),
                    left + 4, listTop + 4, Draw.MUTED, false);
        }
        int rows = Math.max(1, (bottom - listTop) / ROW);
        first = Math.clamp(first, 0, Math.max(0, programs.size() - rows));
        for (int i = first; online && i < Math.min(programs.size(), first + rows); i++) {
            Program program = programs.get(i);
            int y = listTop + 1 + (i - first) * ROW;
            if (program.name.equals(selected)) {
                graphics.fill(left, y, left + contentWidth(), y + ROW, Draw.SELECTION);
            }
            Draw.icon(graphics, App.PACKAGES, left + 3, y);
            String label = program.name + "  v" + program.version + "  " + program.author + (program.mine ? " *" : "");
            graphics.text(font, Draw.fit(font, label, contentWidth() - 24), left + 19, y + 3, Draw.TEXT, false);
        }

        if (script != null) {
            boolean second = description != null;
            graphics.text(font, Draw.fit(font, Draw.text(second ? "description" : "script_file"), contentWidth() - 6),
                    left + 3, bottom + 2, Draw.TEXT, false);
            String typed = second ? description.toString() : script.toString();
            while (!typed.isEmpty() && font.width(typed + "_") > contentWidth() - 6) {
                typed = typed.substring(1);
            }
            graphics.text(font, typed + "_", left + 3, bottom + 12, Draw.TITLE, false);
            return;
        }
        Program program = selected();
        String text = program == null ? Draw.text("install_hint") : program.description;
        List<String> wrapped = wrap(font, text, contentWidth() - 6);
        for (int i = 0; i < Math.min(2, wrapped.size()); i++) {
            String line = i == 1 && wrapped.size() > 2 ? Draw.fit(font, wrapped.get(1) + "...", contentWidth() - 6) : wrapped.get(i);
            graphics.text(font, line, left + 3, bottom + 2 + i * 10, Draw.MUTED, false);
        }
        if (wrapped.size() > 2 && Draw.inside(mouseX, mouseY, left, bottom, contentWidth(), FOOTER)) {
            graphics.setTooltipForNextFrame(font, Component.literal(text), mouseX, mouseY);
        }
    }

    private static List<String> wrap(Font font, String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : Arrays.asList(text.split(" "))) {
            if (!line.isEmpty() && font.width(line + " " + word) > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) {
                line.append(' ');
            }
            line.append(word);
        }
        lines.add(Draw.fit(font, line.toString(), width));
        return lines;
    }

    @Override
    void click(Font font, double mouseX, double mouseY, boolean doubleClick) {
        if (toolbar.click(mouseX, mouseY)) {
            return;
        }
        confirming = false;
        int index = first + (int) Math.floor((mouseY - listTop - 1) / ROW);
        if (mouseY >= listTop && mouseY < contentY() + contentHeight() - FOOTER) {
            script = null;
            selected = index >= 0 && index < programs.size() ? programs.get(index).name : null;
        }
    }

    @Override
    void scroll(double amount) {
        first -= (int) Math.signum(amount) * 2;
    }

    @Override
    void type(String text) {
        if (description != null) {
            if (description.length() < Limits.MAX_DESCRIPTION) {
                description.append(text);
            }
        } else if (script != null && text.matches("[A-Za-z0-9._+/~-]") && script.length() < 80) {
            script.append(text);
        }
    }

    @Override
    void key(KeyEvent event) {
        if (script == null) {
            return;
        }
        StringBuilder typed = description != null ? description : script;
        if (event.key() == InputConstants.KEY_BACKSPACE && !typed.isEmpty()) {
            typed.setLength(typed.length() - 1);
        } else if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            if (script.isEmpty()) {
                script = null;
            } else if (description == null) {
                description = new StringBuilder();
            } else {
                desktop.send(ComputerActionPayload.Action.PUBLISH, 0, script.toString(), description.toString());
                script = null;
                description = null;
            }
        }
    }
}
