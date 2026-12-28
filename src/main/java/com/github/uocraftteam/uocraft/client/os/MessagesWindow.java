package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.os.OsLimits;
import com.github.uocraftteam.uocraft.os.OsRequestPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Live messages to who is logged in (write and wall) and the mailbox. */
final class MessagesWindow extends OsWindow {
    private final List<String> chat = new ArrayList<>();
    private String mailbox = "";
    private boolean mail;
    private String message = "";
    private int up;
    private final TextBuffer to = new TextBuffer(OsLimits.MAX_USERNAME, false);
    private final TextBuffer text = new TextBuffer(OsLimits.MAX_MESSAGE, false);
    private TextBuffer typing = text;
    boolean unread;

    MessagesWindow(OsScreen os) {
        super(os, "messages", 120, 30, 240, 170);
    }

    @Override
    void reset() {
        chat.clear();
        mailbox = "";
        message = "";
        if (open) {
            opened();
        }
    }

    @Override
    void opened() {
        unread = false;
        os.send(OsRequestPayload.MAIL_READ, "", "", 0);
    }

    @Override
    void changed() {
        os.send(OsRequestPayload.MAIL_READ, "", "", 0);
    }

    void mailbox(String content) {
        mailbox = content;
    }

    void received(String line) {
        chat.add(line);
        if (chat.size() > 100) {
            chat.removeFirst();
        }
        up = 0;
    }

    void result(String error) {
        message = error;
    }

    private static Component label(String key) {
        return Component.translatable("os.uocraft.messages." + key);
    }

    private void send() {
        String target = to.get().strip();
        String body = text.get().strip();
        if (body.isEmpty() || mail && target.isEmpty()) {
            return;
        }
        message = "";
        os.send(mail ? OsRequestPayload.MAIL_SEND : OsRequestPayload.SAY, target, body, 0);
        if (!mail) {
            received("> " + (target.isEmpty() ? label("everyone").getString() : target) + ": " + body);
        }
        text.set("");
    }

    private void tab(boolean toMail) {
        mail = toMail;
        up = 0;
        message = "";
        unread = false;
    }

    @Override
    void content(int x, int y, int w, int h, boolean focused) {
        int bx = x + 3;
        bx += tabButton(bx, y + 3, label("chat"), !mail, () -> tab(false)) + 2;
        bx += tabButton(bx, y + 3, label("mail"), mail, () -> tab(true)) + 2;
        if (mail && !mailbox.isEmpty()) {
            button(x + w - 3 - buttonWidth(label("empty")), y + 3, label("empty"),
                    () -> os.send(OsRequestPayload.MAIL_CLEAR, "", "", 0));
        }

        int top = y + 18;
        int bottom = y + h - 44;
        g.fill(x + 2, top, x + w - 2, bottom, Draw.DEEP);
        List<FormattedCharSequence> lines = new ArrayList<>();
        List<String> source = mail ? mailbox.strip().lines().toList() : chat;
        if (source.isEmpty()) {
            source = List.of(label(mail ? "no_mail" : "no_chat").getString());
        }
        for (String line : source) {
            if (line.isEmpty()) {
                lines.add(FormattedCharSequence.EMPTY);
            } else {
                lines.addAll(font.split(Component.literal(line), w - 14));
            }
        }
        int rows = Math.max(1, (bottom - top - 2) / Draw.ROW);
        up = Math.max(0, Math.min(up, lines.size() - rows));
        int first = Math.max(0, lines.size() - rows - up);
        for (int i = first; i < Math.min(lines.size(), first + rows); i++) {
            g.text(font, lines.get(i), x + 5, top + 2 + (i - first) * Draw.ROW, Draw.INK, false);
        }
        Draw.scrollbar(g, x + w - 5, top, bottom - top, lines.size(), rows, first);

        Component toLabel = label("to");
        Component textLabel = label("text");
        int fx = x + 8 + Math.max(font.width(toLabel), font.width(textLabel));
        Draw.text(g, font, toLabel.getString(), x + 4, y + h - 39, Draw.DIM);
        field(fx, y + h - 42, 100, to, focused && typing == to, () -> typing = to);
        if (to.get().isEmpty() && !mail && !(focused && typing == to)) {
            Draw.fit(g, font, label("everyone").getString(), fx + 3, y + h - 39, 94, Draw.DIM);
        }
        Draw.text(g, font, textLabel.getString(), x + 4, y + h - 24, Draw.DIM);
        int send = buttonWidth(label("send"));
        field(fx, y + h - 27, x + w - 6 - send - fx, text, focused && typing == text, () -> typing = text);
        button(x + w - 3 - send, y + h - 27, label("send"), this::send);
        Draw.fit(g, font, message, x + 4, y + h - 11, w - 8, Draw.ERROR);
    }

    private int tabButton(int x, int y, Component label, boolean active, Runnable action) {
        int width = button(x, y, label, action);
        if (active) {
            g.fill(x, y + 11, x + width, y + 13, Draw.ACCENT);
        }
        return width;
    }

    @Override
    boolean key(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            if (typing == to) {
                typing = text;
            } else {
                send();
            }
            return true;
        }
        if (event.key() == InputConstants.KEY_TAB) {
            typing = typing == to ? text : to;
            return true;
        }
        return typing.key(event);
    }

    @Override
    void type(CharacterEvent event) {
        typing.type(event.codepoint());
    }

    @Override
    void scroll(double px, double py, int rows) {
        up = Math.max(0, up - rows);
    }
}
