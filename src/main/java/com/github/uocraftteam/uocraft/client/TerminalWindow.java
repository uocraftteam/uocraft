package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.Shell;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.List;

final class TerminalWindow extends OsWindow {
    private static final int MAX_SCROLLBACK = 400;
    private static final int MAX_HISTORY = 50;

    private final List<String> log = new ArrayList<>();
    private final List<String> history = new ArrayList<>();
    private final TextField input = new TextField(Shell.MAX_LINE);
    private int historyAt;
    /** Lines scrolled up from the bottom. */
    private int scrolled;

    TerminalWindow(OsScreen os) {
        super(os, Icon.TERMINAL, "terminal", 336, 160);
        log.add(translate("welcome"));
    }

    /** Runs a command as if it had been typed. */
    void run(String command) {
        append(os.prompt() + command);
        if (!command.isBlank()) {
            history.remove(command);
            history.add(command);
            if (history.size() > MAX_HISTORY) {
                history.removeFirst();
            }
            send(ComputerRequest.Op.COMMAND, command, "");
        }
        historyAt = history.size();
        input.set("");
        scrolled = 0;
    }

    private void append(String line) {
        log.add(line);
        while (log.size() > MAX_SCROLLBACK) {
            log.removeFirst();
        }
    }

    @Override
    void receive(ComputerReply reply) {
        if (reply.kind() == ComputerReply.Kind.CLEAR) {
            log.clear();
        } else if (reply.kind() == ComputerReply.Kind.OUTPUT) {
            reply.lines().forEach(this::append);
            scrolled = 0;
        }
    }

    private List<String> wrap(int columns) {
        List<String> rows = new ArrayList<>();
        for (String line : log) {
            int from = 0;
            do {
                rows.add(line.substring(from, Math.min(line.length(), from + columns)));
                from += columns;
            } while (from < line.length());
        }
        return rows;
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        graphics.fill(content.x(), content.y(), content.right(), content.bottom(), 0xFF0D1014);
        List<String> rows = wrap(Math.max(8, (content.width() - 6) / Theme.CELL));
        int visible = Math.max(0, (content.height() - 4) / LINE - 1);
        scrolled = Math.clamp(scrolled, 0, Math.max(0, rows.size() - visible));
        int first = Math.max(0, rows.size() - visible - scrolled);
        int y = content.y() + 3;
        for (int i = first; i < rows.size() && i < first + visible; i++, y += LINE) {
            Theme.monospaced(graphics, font, rows.get(i), content.x() + 3, y, Theme.TEXT);
        }
        if (scrolled == 0) {
            input.drawMonospaced(graphics, font, os.prompt(), content.x() + 3, y, content.width() - 6, focused);
        }
    }

    @Override
    void key(KeyEvent event) {
        if (event.isConfirmation()) {
            run(input.value());
        } else if (event.isUp() || event.isDown()) {
            historyAt = Math.clamp(historyAt + (event.isUp() ? -1 : 1), 0, history.size());
            input.set(historyAt < history.size() ? history.get(historyAt) : "");
            scrolled = 0;
        } else if (event.key() == InputConstants.KEY_PAGEUP) {
            scrolled += 5;
        } else if (event.key() == InputConstants.KEY_PAGEDOWN) {
            scrolled -= 5;
        } else if (event.hasControlDown() && event.shortcutKey() == 'l') {
            log.clear();
        } else if (event.hasControlDown() && event.shortcutKey() == 'c') {
            append(os.prompt() + input.value() + "^C");
            input.set("");
        } else if (input.key(event)) {
            scrolled = 0;
        }
    }

    @Override
    void type(String text) {
        input.type(text);
        scrolled = 0;
    }

    @Override
    void scroll(int lines) {
        scrolled -= lines;
    }
}
