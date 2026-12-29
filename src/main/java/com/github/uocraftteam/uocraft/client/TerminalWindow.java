package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.Shell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class TerminalWindow extends OsWindow {
    private static final int MAX_SCROLLBACK = 400;
    private static final int MAX_HISTORY = 50;

    private record Saved(List<String> log, List<String> history) {
    }

    /** A place of the output: line of the log and character of it. */
    private record Place(int line, int column) implements Comparable<Place> {
        @Override
        public int compareTo(Place other) {
            return line != other.line ? Integer.compare(line, other.line) : Integer.compare(column, other.column);
        }
    }

    /** A line of the screen: part of a line of the log. */
    private record Row(int line, int from, String text) {
    }

    private final List<String> log = new ArrayList<>();
    private final List<String> history = new ArrayList<>();
    private final TextField input = new TextField(Shell.MAX_LINE);
    private int historyAt;
    /** Lines scrolled up from the bottom. */
    private int scrolled;
    private @Nullable Place anchor;
    private @Nullable Place head;

    TerminalWindow(OsScreen os) {
        super(os, Program.TERMINAL);
        log.add(translate("welcome"));
    }

    @Override
    Object save() {
        return new Saved(List.copyOf(log), List.copyOf(history));
    }

    @Override
    void restore(Object state) {
        Saved saved = (Saved) state;
        log.clear();
        log.addAll(saved.log());
        history.addAll(saved.history());
        historyAt = history.size();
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
            anchor = null;
        }
    }

    private void clear() {
        log.clear();
        anchor = null;
        scrolled = 0;
    }

    @Override
    void receive(ComputerReply reply) {
        if (reply.kind() == ComputerReply.Kind.CLEAR || reply.kind() == ComputerReply.Kind.OUTPUT) {
            if (reply.kind() == ComputerReply.Kind.CLEAR) {
                clear();
            }
            reply.lines().forEach(this::append);
            scrolled = 0;
        } else if (reply.kind() == ComputerReply.Kind.COMPLETION && !reply.lines().isEmpty()
                && reply.lines().getFirst().equals(input.beforeCursor())) {
            List<String> choices = reply.lines().subList(1, reply.lines().size());
            if (!choices.isEmpty()) {
                append(os.prompt() + input.value());
                append(String.join("  ", choices));
            }
            input.replaceBeforeCursor(reply.title());
            scrolled = 0;
        }
    }

    private List<Row> wrap(int columns) {
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < log.size(); i++) {
            String line = log.get(i);
            int from = 0;
            do {
                rows.add(new Row(i, from, line.substring(from, Math.min(line.length(), from + columns))));
                from += columns;
            } while (from < line.length());
        }
        return rows;
    }

    private int columns(Area content) {
        return Math.max(8, (content.width() - 6) / Theme.CELL);
    }

    private int visibleRows(Area content) {
        return Math.max(0, (content.height() - 4) / LINE - 1);
    }

    private int firstRow(Area content, List<Row> rows) {
        int visible = visibleRows(content);
        scrolled = Math.clamp(scrolled, 0, Math.max(0, rows.size() - visible));
        return Math.max(0, rows.size() - visible - scrolled);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        graphics.fill(content.x(), content.y(), content.right(), content.bottom(), Theme.SUNKEN);
        List<Row> rows = wrap(columns(content));
        int visible = visibleRows(content);
        int first = firstRow(content, rows);
        Place from = null;
        Place to = null;
        if (anchor != null && head != null && !anchor.equals(head)) {
            from = anchor.compareTo(head) < 0 ? anchor : head;
            to = from == anchor ? head : anchor;
        }
        int y = content.y() + 3;
        for (int i = first; i < rows.size() && i < first + visible; i++, y += LINE) {
            Row row = rows.get(i);
            if (from != null) {
                Place start = new Place(row.line(), row.from());
                Place end = new Place(row.line(), row.from() + row.text().length());
                if (from.compareTo(end) <= 0 && to.compareTo(start) > 0) {
                    int left = from.compareTo(start) > 0 ? from.column() - row.from() : 0;
                    int right = to.compareTo(end) < 0 ? to.column() - row.from() : row.text().length();
                    graphics.fill(content.x() + 3 + left * Theme.CELL, y - 1,
                            content.x() + 3 + right * Theme.CELL, y + 9, Theme.SELECTION);
                }
            }
            Theme.monospaced(graphics, font, row.text(), content.x() + 3, y, Theme.TEXT);
        }
        if (scrolled == 0) {
            input.drawMonospaced(graphics, font, os.prompt(), content.x() + 3, y, content.width() - 6, focused);
        }
    }

    private @Nullable Place placeAt(Area content, double x, double y) {
        List<Row> rows = wrap(columns(content));
        if (rows.isEmpty()) {
            return null;
        }
        int first = firstRow(content, rows);
        int last = Math.min(rows.size(), first + visibleRows(content)) - 1;
        int index = Math.clamp(first + (int) Math.floor((y - content.y() - 2) / LINE), first, Math.max(first, last));
        Row row = rows.get(index);
        int column = Math.clamp((int) Math.round((x - content.x() - 3) / Theme.CELL), 0, row.text().length());
        return new Place(row.line(), row.from() + column);
    }

    @Override
    void click(Area content, double x, double y, boolean doubleClick) {
        anchor = head = placeAt(content, x, y);
    }

    @Override
    void drag(Area content, double x, double y) {
        // Dragging beyond the edges scrolls
        if (y < content.y()) {
            scrolled++;
        } else if (y > content.bottom()) {
            scrolled--;
        }
        head = placeAt(content, x, y);
    }

    private String selection() {
        if (anchor == null || head == null || anchor.equals(head)) {
            return "";
        }
        Place from = anchor.compareTo(head) < 0 ? anchor : head;
        Place to = from == anchor ? head : anchor;
        StringBuilder text = new StringBuilder();
        for (int i = from.line(); i <= to.line() && i < log.size(); i++) {
            String line = log.get(i);
            int start = i == from.line() ? Math.min(from.column(), line.length()) : 0;
            int end = i == to.line() ? Math.min(to.column(), line.length()) : line.length();
            text.append(line, start, Math.max(start, end));
            if (i < to.line()) {
                text.append('\n');
            }
        }
        return text.toString();
    }

    @Override
    void key(KeyEvent event) {
        boolean control = event.hasControlDown() && !event.hasAltDown();
        if (event.isConfirmation()) {
            anchor = null;
            run(input.value());
        } else if (event.isCycleFocus()) {
            send(ComputerRequest.Op.COMPLETE, input.beforeCursor(), "");
        } else if (event.isUp() || event.isDown()) {
            historyAt = Math.clamp(historyAt + (event.isUp() ? -1 : 1), 0, history.size());
            input.set(historyAt < history.size() ? history.get(historyAt) : "");
            scrolled = 0;
        } else if (event.key() == InputConstants.KEY_PAGEUP) {
            scrolled += 5;
        } else if (event.key() == InputConstants.KEY_PAGEDOWN) {
            scrolled -= 5;
        } else if (control && event.shortcutKey() == 'l') {
            clear();
        } else if (control && event.shortcutKey() == 'c') {
            if (event.hasShiftDown()) {
                String selected = selection();
                if (!selected.isEmpty()) {
                    Minecraft.getInstance().keyboardHandler.setClipboard(selected);
                }
            } else {
                append(os.prompt() + input.value() + "^C");
                input.set("");
                anchor = null;
                scrolled = 0;
            }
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
