package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** The machines of the local network and whether they are on. */
final class NetworkWindow extends OsWindow {
    private static final int ROW = 12;

    private record Machine(String address, String name, boolean server, boolean up, boolean self, boolean web, boolean ssh) {
    }

    private final List<Machine> machines = new ArrayList<>();
    private String error = "";
    private String selected = "";
    private int scrolled;

    NetworkWindow(OsScreen os) {
        super(os, Icon.NETWORK, "network", 240, 130);
        send(ComputerRequest.Op.NETWORK, "", "");
    }

    @Override
    void receive(ComputerReply reply) {
        if (reply.kind() != ComputerReply.Kind.NETWORK) {
            return;
        }
        error = reply.error();
        machines.clear();
        for (String line : reply.lines()) {
            String[] parts = line.split("\t", -1);
            machines.add(new Machine(parts[0], parts[1], parts[2].equals("server"), parts[3].equals("up"),
                    parts[4].contains("self,"), parts[4].contains("web,"), parts[4].contains("ssh,")));
        }
    }

    private Area refreshButton(Area content) {
        return new Area(content.right() - 62, content.y() + 2, 60, Theme.BUTTON);
    }

    private Area list(Area content) {
        return new Area(content.x(), content.y() + 16, content.width(), content.height() - 27);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        Theme.text(graphics, font, Theme.fit(font, "10.0.0.0/24", content.width() - 70), content.x() + 4, content.y() + 4, Theme.ACCENT);
        Theme.button(graphics, font, refreshButton(content), translate("refresh"), refreshButton(content).contains(mouseX, mouseY));
        Area list = list(content);
        graphics.fill(list.x(), list.y(), list.right(), list.bottom(), 0xFF171B21);
        if (!error.isEmpty()) {
            graphics.textWithWordWrap(font, net.minecraft.network.chat.Component.literal(translate("page." + error)),
                    list.x() + 4, list.y() + 4, list.width() - 8, Theme.BAD, false);
        }
        int visible = Math.max(1, list.height() / ROW);
        scrolled = Math.clamp(scrolled, 0, Math.max(0, machines.size() - visible));
        for (int i = scrolled; i < machines.size() && i < scrolled + visible; i++) {
            Machine machine = machines.get(i);
            int y = list.y() + (i - scrolled) * ROW;
            if (machine.name().equals(selected)) {
                graphics.fill(list.x(), y, list.right(), y + ROW, Theme.SELECTION);
            }
            graphics.fill(list.x() + 4, y + 4, list.x() + 9, y + 9, machine.up() ? Theme.GOOD : Theme.BAD);
            String tag = !machine.up() ? translate("net.down") : machine.server() ? translate("net.server")
                    : machine.self() ? translate("net.you")
                    : ((machine.web() ? "web " : "") + (machine.ssh() ? "ssh" : "")).strip();
            int tagWidth = font.width(tag);
            int addressX = list.right() - 4 - Math.max(tagWidth, 44) - font.width(machine.address()) - 6;
            Theme.text(graphics, font, Theme.fit(font, machine.name(), addressX - list.x() - 18), list.x() + 14, y + 2,
                    machine.up() ? Theme.TEXT : Theme.MUTED);
            Theme.text(graphics, font, machine.address(), addressX, y + 2, Theme.MUTED);
            Theme.text(graphics, font, tag, list.right() - 4 - tagWidth, y + 2, machine.up() ? Theme.ACCENT : Theme.BAD);
        }
        Theme.text(graphics, font, Theme.fit(font, translate("net.hint"), content.width() - 8),
                content.x() + 4, content.bottom() - 9, Theme.MUTED);
    }

    @Override
    void click(Area content, double x, double y, boolean doubleClick) {
        if (refreshButton(content).contains(x, y)) {
            send(ComputerRequest.Op.NETWORK, "", "");
        } else if (list(content).contains(x, y)) {
            int index = scrolled + (int) (y - list(content).y()) / ROW;
            if (index >= machines.size()) {
                return;
            }
            Machine machine = machines.get(index);
            selected = machine.name();
            if (doubleClick && machine.up() && !machine.server()) {
                if (machine.web()) {
                    os.browse("http://" + machine.name() + "/");
                } else if (machine.ssh()) {
                    os.terminal("ssh " + machine.name());
                }
            }
        }
    }

    @Override
    void scroll(int lines) {
        scrolled += lines;
    }
}
