package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.Chat;
import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Messages with the other computers of the network. */
final class ChatWindow extends OsWindow {
    private static final int PEOPLE = 62;

    private record Row(FormattedCharSequence text, int color) {
    }

    private final TextField input = new TextField(Chat.MAX_TEXT);
    private final List<String> targets = new ArrayList<>(List.of(Chat.ALL));
    private final List<String> history = new ArrayList<>();
    private String target = Chat.ALL;
    private String self = "";
    private String error = "";
    private String sending = "";
    private boolean accepting = true;
    private int scrolled;

    ChatWindow(OsScreen os) {
        super(os, Program.CHAT);
        refresh();
    }

    private void refresh() {
        send(ComputerRequest.Op.NETWORK, "", "");
        send(ComputerRequest.Op.CHAT_OPEN, "", "");
    }

    @Override
    Object save() {
        return target;
    }

    @Override
    void restore(Object state) {
        target = (String) state;
    }

    @Override
    void receive(ComputerReply reply) {
        if (reply.kind() == ComputerReply.Kind.NETWORK) {
            targets.clear();
            targets.add(Chat.ALL);
            reply.lines().stream().map(Machine::parse).forEach(machine -> {
                if (machine.self()) {
                    self = machine.name();
                } else if (machine.up() && !machine.server()) {
                    targets.add(machine.name());
                }
            });
            if (!targets.contains(target)) {
                target = Chat.ALL;
            }
        } else if (reply.kind() == ComputerReply.Kind.CHAT) {
            accepting = reply.title().equals("y");
            history.clear();
            history.addAll(reply.lines());
            error = reply.error();
            if (error.isEmpty() && !sending.isEmpty() && input.value().equals(sending)) {
                input.set("");
            }
            sending = "";
            scrolled = 0;
        }
    }

    private Area person(Area content, int index) {
        return new Area(content.x(), content.y() + index * LINE + 1, PEOPLE, LINE);
    }

    private Area settingButton(Area content) {
        return new Area(content.x() + PEOPLE + 2, content.y() + 2, content.width() - PEOPLE - 4, Theme.BUTTON);
    }

    private Area messages(Area content) {
        return new Area(content.x() + PEOPLE, content.y() + 16, content.width() - PEOPLE, content.height() - 40);
    }

    private List<Row> rows(int width) {
        List<Row> rows = new ArrayList<>();
        for (String line : history) {
            String[] parts = line.split("\\|", 4);
            if (parts.length == 4) {
                boolean mine = parts[0].equals(self);
                String who = parts[2] + "@" + parts[0] + (parts[1].equals(Chat.ALL) ? "" : " > " + parts[1]);
                font.split(Component.literal(who + ": " + parts[3]), width)
                        .forEach(text -> rows.add(new Row(text, mine ? Theme.ACCENT : Theme.TEXT)));
            }
        }
        return rows;
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        graphics.fill(content.x(), content.y(), content.x() + PEOPLE, content.bottom(), Theme.PANEL);
        for (int i = 0; i < targets.size(); i++) {
            Area area = person(content, i);
            if (targets.get(i).equals(target)) {
                graphics.fill(area.x(), area.y(), area.right(), area.bottom(), Theme.SELECTION);
            }
            String name = i == 0 ? translate("everyone") : targets.get(i);
            Theme.label(graphics, font, name, area.x() + 3, area.y() + 1, area.width() - 5, Theme.TEXT, mouseX, mouseY);
        }
        Theme.button(graphics, font, settingButton(content), translate(accepting ? "mesg_on" : "mesg_off"), mouseX, mouseY);
        Area messages = messages(content);
        graphics.fill(messages.x(), messages.y(), messages.right(), messages.bottom(), Theme.SUNKEN);
        List<Row> rows = rows(messages.width() - 10);
        int visible = Math.max(1, (messages.height() - 2) / LINE);
        scrolled = Math.clamp(scrolled, 0, Math.max(0, rows.size() - visible));
        int first = Math.max(0, rows.size() - visible - scrolled);
        for (int i = first; i < rows.size() && i < first + visible; i++) {
            graphics.text(font, rows.get(i).text(), messages.x() + 3, messages.y() + 2 + (i - first) * LINE, rows.get(i).color(), false);
        }
        if (rows.isEmpty()) {
            Theme.label(graphics, font, translate("no_messages"), messages.x() + 3, messages.y() + 3, messages.width() - 6,
                    Theme.MUTED, mouseX, mouseY);
        }
        Theme.label(graphics, font, error.isEmpty() ? translate("to", target.equals(Chat.ALL) ? translate("everyone") : target) : error,
                messages.x() + 3, content.bottom() - 22, messages.width() - 6, error.isEmpty() ? Theme.MUTED : Theme.BAD, mouseX, mouseY);
        graphics.fill(messages.x() + 1, content.bottom() - 13, content.right() - 6, content.bottom() - 1, Theme.PANEL);
        input.draw(graphics, font, "> ", messages.x() + 3, content.bottom() - 11, messages.width() - 12, focused);
    }

    @Override
    void click(Area content, double x, double y, boolean doubleClick) {
        for (int i = 0; i < targets.size(); i++) {
            if (hit(person(content, i), x, y)) {
                target = targets.get(i);
                error = "";
                send(ComputerRequest.Op.NETWORK, "", "");
                return;
            }
        }
        if (hit(settingButton(content), x, y)) {
            send(ComputerRequest.Op.MESG, accepting ? "n" : "y", "");
        }
    }

    @Override
    void key(KeyEvent event) {
        if (event.isConfirmation()) {
            if (!input.value().isBlank()) {
                sending = input.value();
                send(ComputerRequest.Op.CHAT_SEND, target, sending);
            }
        } else {
            input.key(event);
        }
    }

    @Override
    void type(String text) {
        input.type(text);
    }

    @Override
    void scroll(int lines) {
        scrolled -= lines;
    }
}
