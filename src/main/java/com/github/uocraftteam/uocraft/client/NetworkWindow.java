package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The machines of the local network and whether they are on, as a map or as a list. */
final class NetworkWindow extends OsWindow {
    private static final int ROW = 12;
    private static final int CELL_WIDTH = 60;
    private static final int CELL_HEIGHT = 30;

    private final List<Machine> machines = new ArrayList<>();
    private String error = "";
    private String selected = "";
    private boolean map = true;
    private int scrolled;

    NetworkWindow(OsScreen os) {
        super(os, Program.NETWORK);
        send(ComputerRequest.Op.NETWORK, "", "");
    }

    @Override
    Object save() {
        return map;
    }

    @Override
    void restore(Object state) {
        map = (Boolean) state;
    }

    @Override
    void receive(ComputerReply reply) {
        if (reply.kind() == ComputerReply.Kind.NETWORK) {
            error = reply.error();
            machines.clear();
            reply.lines().forEach(line -> machines.add(Machine.parse(line)));
        }
    }

    private Area refreshButton(Area content) {
        int width = Math.min(70, font.width(translate("refresh")) + 8);
        return new Area(content.right() - width - 2, content.y() + 2, width, Theme.BUTTON);
    }

    private Area viewButton(Area content) {
        int width = Math.min(50, font.width(translate(map ? "list" : "map")) + 8);
        return new Area(refreshButton(content).x() - width - 2, content.y() + 2, width, Theme.BUTTON);
    }

    private Area list(Area content) {
        return new Area(content.x(), content.y() + 16, content.width(), content.height() - 27);
    }

    private String tag(Machine machine) {
        return !machine.up() ? translate("net.down") : machine.server() ? translate("net.server")
                : machine.self() ? translate("net.you")
                : ((machine.web() ? "web " : "") + (machine.ssh() ? "ssh" : "")).strip();
    }

    private List<Machine> computers() {
        return machines.stream().filter(machine -> !machine.server()).toList();
    }

    private int columns(Area list) {
        return Math.max(1, list.width() / CELL_WIDTH);
    }

    /** Where each machine of the map is: the server on top and the computers in rows below. */
    private Area node(Area list, @Nullable Machine machine, int index) {
        int columns = columns(list);
        if (machine != null && machine.server()) {
            return new Area(list.x() + list.width() / 2 - CELL_WIDTH / 2, list.y() + 2 - scrolled * ROW, CELL_WIDTH, CELL_HEIGHT - 6);
        }
        int inRow = Math.min(columns, computers().size() - index / columns * columns);
        int left = list.x() + (list.width() - inRow * CELL_WIDTH) / 2;
        return new Area(left + index % columns * CELL_WIDTH, list.y() + CELL_HEIGHT + 4 + index / columns * CELL_HEIGHT - scrolled * ROW,
                CELL_WIDTH, CELL_HEIGHT - 6);
    }

    private @Nullable Machine machineAt(Area list, double x, double y) {
        if (!list.contains(x, y)) {
            return null;
        }
        if (!map) {
            int index = scrolled + (int) (y - list.y()) / ROW;
            return index < machines.size() ? machines.get(index) : null;
        }
        List<Machine> computers = computers();
        for (int i = 0; i < computers.size(); i++) {
            if (node(list, computers.get(i), i).contains(x, y)) {
                return computers.get(i);
            }
        }
        return machines.stream().filter(machine -> machine.server() && node(list, machine, 0).contains(x, y)).findFirst().orElse(null);
    }

    private void drawMap(GuiGraphicsExtractor graphics, Area list, int mouseX, int mouseY) {
        List<Machine> computers = computers();
        int columns = columns(list);
        int rows = (computers.size() + columns - 1) / columns;
        int total = CELL_HEIGHT + 4 + rows * CELL_HEIGHT;
        scrolled = Math.clamp(scrolled, 0, Math.max(0, (total - list.height() + ROW - 1) / ROW));
        int middle = list.x() + list.width() / 2;
        // The wires first, so that the machines are drawn over them
        for (int row = 0; row < rows; row++) {
            Area first = node(list, computers.get(row * columns), row * columns);
            int lastIndex = Math.min(computers.size(), (row + 1) * columns) - 1;
            Area last = node(list, computers.get(lastIndex), lastIndex);
            int bus = first.y() - 3;
            graphics.fill(middle, bus - CELL_HEIGHT + 6, middle + 1, bus, Theme.ACCENT);
            graphics.fill(Math.min(middle, first.x() + CELL_WIDTH / 2), bus, Math.max(middle, last.x() + CELL_WIDTH / 2) + 1, bus + 1, Theme.ACCENT);
            for (int i = row * columns; i <= lastIndex; i++) {
                Area node = node(list, computers.get(i), i);
                graphics.fill(node.x() + CELL_WIDTH / 2, bus, node.x() + CELL_WIDTH / 2 + 1, node.y() + 1,
                        computers.get(i).up() ? Theme.ACCENT : Theme.BAD);
            }
        }
        for (Machine machine : machines) {
            Area node = node(list, machine, computers.indexOf(machine));
            if (machine.name().equals(selected)) {
                graphics.fill(node.x() + 1, node.y(), node.right() - 1, node.bottom(), Theme.SELECTION);
            }
            int center = node.x() + node.width() / 2;
            (machine.server() ? Icon.SERVER : Icon.COMPUTER).draw(graphics, center - 6, node.y() + 2);
            graphics.fill(center + 6, node.y() + 2, center + 10, node.y() + 6, machine.up() ? Theme.GOOD : Theme.BAD);
            String name = Theme.fit(font, machine.name(), node.width() - 2);
            Theme.text(graphics, font, name, center - font.width(name) / 2, node.y() + 14,
                    machine.self() ? Theme.WARNING : machine.up() ? Theme.TEXT : Theme.MUTED);
            if (node.contains(mouseX, mouseY) && list.contains(mouseX, mouseY)) {
                graphics.setTooltipForNextFrame(Component.literal(machine.name() + "  " + machine.address() + "  " + tag(machine)), mouseX, mouseY);
            }
        }
    }

    private void drawList(GuiGraphicsExtractor graphics, Area list, int mouseX, int mouseY) {
        int visible = Math.max(1, list.height() / ROW);
        scrolled = Math.clamp(scrolled, 0, Math.max(0, machines.size() - visible));
        for (int i = scrolled; i < machines.size() && i < scrolled + visible; i++) {
            Machine machine = machines.get(i);
            int y = list.y() + (i - scrolled) * ROW;
            if (machine.name().equals(selected)) {
                graphics.fill(list.x(), y, list.right(), y + ROW, Theme.SELECTION);
            }
            graphics.fill(list.x() + 4, y + 4, list.x() + 9, y + 9, machine.up() ? Theme.GOOD : Theme.BAD);
            String tag = tag(machine);
            int tagWidth = font.width(tag);
            int addressX = list.right() - 6 - Math.max(tagWidth, 44) - font.width(machine.address()) - 6;
            Theme.label(graphics, font, machine.name(), list.x() + 14, y + 2, addressX - list.x() - 18,
                    machine.up() ? Theme.TEXT : Theme.MUTED, mouseX, mouseY);
            Theme.text(graphics, font, machine.address(), addressX, y + 2, Theme.MUTED);
            Theme.text(graphics, font, tag, list.right() - 6 - tagWidth, y + 2, machine.up() ? Theme.ACCENT : Theme.BAD);
        }
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        Theme.label(graphics, font, "10.0.0.0/24", content.x() + 4, content.y() + 4,
                viewButton(content).x() - content.x() - 8, Theme.ACCENT, mouseX, mouseY);
        Theme.button(graphics, font, viewButton(content), translate(map ? "list" : "map"), mouseX, mouseY);
        Theme.button(graphics, font, refreshButton(content), translate("refresh"), mouseX, mouseY);
        Area list = list(content);
        graphics.fill(list.x(), list.y(), list.right(), list.bottom(), 0xFF171B21);
        if (!error.isEmpty()) {
            graphics.textWithWordWrap(font, Component.literal(translate("page." + error)),
                    list.x() + 4, list.y() + 4, list.width() - 8, Theme.BAD, false);
        }
        graphics.enableScissor(list.x(), list.y(), list.right(), list.bottom());
        if (map) {
            drawMap(graphics, list, mouseX, mouseY);
        } else {
            drawList(graphics, list, mouseX, mouseY);
        }
        graphics.disableScissor();
        Theme.label(graphics, font, translate("net.hint"), content.x() + 4, content.bottom() - 9, content.width() - 12,
                Theme.MUTED, mouseX, mouseY);
    }

    @Override
    void click(Area content, double x, double y, boolean doubleClick) {
        if (hit(refreshButton(content), x, y)) {
            send(ComputerRequest.Op.NETWORK, "", "");
        } else if (hit(viewButton(content), x, y)) {
            map = !map;
            scrolled = 0;
        } else {
            Machine machine = machineAt(list(content), x, y);
            if (machine == null) {
                return;
            }
            selected = machine.name();
            if (doubleClick && machine.up()) {
                if (machine.server() || machine.web()) {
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
