package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.os.OsRequestPayload;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Who is connected to the server and how full it is. */
final class StatusWindow extends OsWindow {
    private List<String[]> rows = new ArrayList<>();
    private int first;

    StatusWindow(OsScreen os) {
        super(os, "status", 190, 22, 196, 164);
    }

    @Override
    void opened() {
        os.send(OsRequestPayload.STATUS, "", "", 0);
    }

    @Override
    void reset() {
        rows = new ArrayList<>();
        if (open) {
            opened();
        }
    }

    void received(String data) {
        rows = data.lines().map(line -> line.split("\t")).toList();
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("os.uocraft.status." + key, args);
    }

    @Override
    void content(int x, int y, int w, int h, boolean focused) {
        int at = y + 5;
        int users = 0;
        for (String[] row : rows) {
            switch (row[0]) {
                case "host" -> {
                    Draw.fit(g, font, label("host", row[1]).getString(), x + 6, at, w - 12, Draw.ACCENT);
                    at += 14;
                }
                case "files", "chars" -> {
                    long used = Long.parseLong(row[1]);
                    long max = Long.parseLong(row[2]);
                    Draw.fit(g, font, label(row[0], used, max).getString(), x + 6, at, w - 12, Draw.INK);
                    g.fill(x + 6, at + 10, x + w - 6, at + 14, Draw.DEEP);
                    g.fill(x + 6, at + 10, x + 6 + (int) Math.min(w - 12, (w - 12) * used / max), at + 14,
                            used * 10 > max * 9 ? Draw.ERROR : Draw.ACCENT);
                    at += 19;
                }
                default -> users++;
            }
        }
        Draw.text(g, font, label("accounts").getString(), x + 6, at, Draw.DIM);
        at += 12;
        int visible = Math.max(1, (y + h - at) / 11);
        first = Math.max(0, Math.min(first, users - visible));
        int index = 0;
        for (String[] row : rows) {
            if (row[0].equals("user") && index++ >= first && index <= first + visible) {
                boolean online = row[2].equals("1");
                g.fill(x + 7, at + 2, x + 11, at + 6, online ? Draw.ACCENT : Draw.LINE);
                String name = row[3].equals("1") ? row[1] + " (" + label("admin").getString() + ")" : row[1];
                Draw.fit(g, font, name, x + 15, at, w - 80, online ? Draw.INK : Draw.DIM);
                Component state = label(online ? "online" : "offline");
                Draw.text(g, font, state.getString(), x + w - 6 - font.width(state), at, Draw.DIM);
                at += 11;
            }
        }
    }

    @Override
    void scroll(double px, double py, int rows) {
        first = Math.max(0, first + rows);
    }
}
