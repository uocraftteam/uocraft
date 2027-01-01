package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;

/** How full the server of the network is, and the players it knows. */
final class ServerWindow extends OsWindow {
    private static final long REFRESH_MILLIS = 2000;

    private record Usage(String name, int used, int max) {
    }

    private record Account(String name, String computer) {
    }

    private final List<Usage> usages = new ArrayList<>();
    private final List<Account> accounts = new ArrayList<>();
    private String address = "";
    private String error = "";
    private long asked;
    private int scrolled;

    ServerWindow(OsScreen os) {
        super(os, Icon.SERVER, "server", 220, 160);
        refresh();
    }

    private void refresh() {
        asked = Util.getMillis();
        send(ComputerRequest.Op.SERVER, "", "");
    }

    @Override
    void receive(ComputerReply reply) {
        if (reply.kind() != ComputerReply.Kind.SERVER) {
            return;
        }
        error = reply.error();
        usages.clear();
        accounts.clear();
        for (String line : reply.lines()) {
            String[] parts = line.split("\t", -1);
            switch (parts[0]) {
                case "server" -> address = parts[1];
                case "user" -> accounts.add(new Account(parts[1], parts[2]));
                default -> usages.add(new Usage(parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
            }
        }
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        if (Util.getMillis() - asked > REFRESH_MILLIS) {
            refresh();
        }
        int x = content.x() + 5;
        int y = content.y() + 4;
        int width = content.width() - 10;
        if (!error.isEmpty()) {
            graphics.textWithWordWrap(font, Component.literal(translate("page." + error)), x, y, width, Theme.BAD, false);
            return;
        }
        Theme.text(graphics, font, translate("server.address", address), x, y, Theme.ACCENT);
        y += 13;
        for (Usage usage : usages) {
            Theme.text(graphics, font, translate("server." + usage.name(), usage.used(), usage.max()), x, y, Theme.TEXT);
            graphics.fill(x, y + 10, x + width, y + 13, Theme.PANEL);
            graphics.fill(x, y + 10, x + Math.min(width, width * usage.used() / usage.max()), y + 13,
                    usage.used() * 10 > usage.max() * 9 ? Theme.BAD : Theme.GOOD);
            y += 17;
        }
        Theme.text(graphics, font, translate("server.players"), x, y, Theme.MUTED);
        Area list = new Area(content.x(), y + 11, content.width(), content.bottom() - y - 11);
        graphics.fill(list.x(), list.y(), list.right(), list.bottom(), 0xFF171B21);
        int visible = Math.max(1, (list.height() - 2) / LINE);
        scrolled = Math.clamp(scrolled, 0, Math.max(0, accounts.size() - visible));
        for (int i = scrolled; i < Math.min(accounts.size(), scrolled + visible); i++) {
            Account account = accounts.get(i);
            boolean online = !account.computer().isEmpty();
            int row = list.y() + 2 + (i - scrolled) * LINE;
            graphics.fill(x, row + 2, x + 5, row + 7, online ? Theme.GOOD : Theme.MUTED);
            String where = online ? account.computer() : translate("server.away");
            Theme.text(graphics, font, Theme.fit(font, account.name(), width - 24 - font.width(where)), x + 9, row,
                    online ? Theme.TEXT : Theme.MUTED);
            Theme.text(graphics, font, where, x + width - 4 - font.width(where), row, Theme.MUTED);
        }
        Theme.scrollbar(graphics, list, accounts.size(), visible, scrolled);
    }

    @Override
    void scroll(int lines) {
        scrolled += lines;
    }
}
