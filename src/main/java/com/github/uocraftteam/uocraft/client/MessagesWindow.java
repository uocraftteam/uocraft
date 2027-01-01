package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.Limits;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Live messages to the players using a computer of the network, and the mailbox. */
final class MessagesWindow extends OsWindow {
    private record Mail(String from, String date, String text) {
    }

    private final List<Mail> mails = new ArrayList<>();
    private final TextField to = new TextField(32);
    private final TextField text = new TextField(Limits.MAX_MESSAGE);
    private boolean showingMail;
    private boolean writingTo;
    private String status = "";
    private boolean failed;
    /** What was sent, to show it in the chat or to give it back if it could not be delivered. */
    private String sent = "";
    /** Lines scrolled up from the bottom. */
    private int scrolled;

    MessagesWindow(OsScreen os) {
        super(os, Icon.MESSAGES, "messages", 270, 160);
        send(ComputerRequest.Op.READ_MAIL, "", "");
    }

    void showMail(boolean mail) {
        showingMail = mail;
        scrolled = 0;
        status = "";
    }

    boolean showsMail() {
        return showingMail;
    }

    @Override
    void receive(ComputerReply reply) {
        switch (reply.kind()) {
            case MAILBOX -> {
                mails.clear();
                for (String line : reply.lines()) {
                    String[] parts = line.split("\t", 3);
                    mails.add(new Mail(parts[0], parts[1], parts[2]));
                }
                if (!reply.error().isEmpty()) {
                    failed = true;
                    status = translate("messages." + reply.error());
                }
            }
            case NOTICE -> {
                scrolled = 0;
                if (reply.title().equals("mail")) {
                    send(ComputerRequest.Op.READ_MAIL, "", "");
                }
            }
            case SENT -> {
                failed = !reply.error().isEmpty();
                if (failed) {
                    status = translate("messages." + reply.error());
                    if (text.value().isEmpty()) {
                        text.set(sent);
                    }
                } else if (showingMail) {
                    status = translate("messages.sent");
                } else {
                    os.chat("> " + (reply.title().isEmpty() ? translate("messages.everyone") : reply.title()) + ": " + sent);
                }
            }
            default -> {
            }
        }
    }

    private void submit() {
        if (text.value().isBlank() || showingMail && to.value().isBlank()) {
            return;
        }
        sent = text.value().strip();
        send(showingMail ? ComputerRequest.Op.MAIL : ComputerRequest.Op.SAY, to.value().strip(), sent);
        text.set("");
        status = "";
        scrolled = 0;
    }

    private Area tab(Area content, boolean mail) {
        return new Area(content.x() + (mail ? 64 : 2), content.y() + 2, 60, Theme.BUTTON);
    }

    private Area clearButton(Area content) {
        return new Area(content.right() - 62, content.y() + 2, 60, Theme.BUTTON);
    }

    private Area list(Area content) {
        return new Area(content.x(), content.y() + 17, content.width(), content.height() - 58);
    }

    private int labelWidth() {
        return Math.max(font.width(translate("messages.to")), font.width(translate("messages.text"))) + 8;
    }

    private Area toField(Area content) {
        return new Area(content.x() + labelWidth(), content.bottom() - 39, 110, 13);
    }

    private Area textField(Area content) {
        int left = content.x() + labelWidth();
        return new Area(left, content.bottom() - 24, content.right() - 54 - left, 13);
    }

    private Area sendButton(Area content) {
        return new Area(content.right() - 52, content.bottom() - 24, 50, 13);
    }

    private List<FormattedCharSequence> rows(int width) {
        List<FormattedCharSequence> rows = new ArrayList<>();
        if (showingMail) {
            for (Mail mail : mails) {
                rows.addAll(font.split(Component.literal(mail.from() + "  " + mail.date()).withColor(Theme.ACCENT), width));
                rows.addAll(font.split(Component.literal(mail.text()), width));
                rows.add(FormattedCharSequence.EMPTY);
            }
        } else {
            os.chat().forEach(line -> rows.addAll(font.split(Component.literal(line), width)));
        }
        if (rows.isEmpty()) {
            rows.addAll(font.split(Component.literal(translate(showingMail ? "messages.no_mail" : "messages.no_chat"))
                    .withColor(Theme.MUTED), width));
        }
        return rows;
    }

    private void drawField(GuiGraphicsExtractor graphics, Area area, TextField field, String hint, boolean active) {
        graphics.fill(area.x(), area.y(), area.right(), area.bottom(), Theme.PANEL);
        graphics.outline(area.x(), area.y(), area.width(), area.height(), active ? Theme.ACCENT : Theme.BORDER);
        if (field.value().isEmpty() && !active) {
            Theme.text(graphics, font, Theme.fit(font, hint, area.width() - 6), area.x() + 3, area.y() + 3, Theme.MUTED);
        }
        field.draw(graphics, font, "", area.x() + 3, area.y() + 3, area.width() - 6, active);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        for (boolean mail : new boolean[]{false, true}) {
            Area tab = tab(content, mail);
            Theme.button(graphics, font, tab, translate(mail ? "messages.mail" : "messages.chat"), tab.contains(mouseX, mouseY));
            if (mail == showingMail) {
                graphics.fill(tab.x(), tab.bottom(), tab.right(), tab.bottom() + 1, Theme.ACCENT);
            }
        }
        if (showingMail && !mails.isEmpty()) {
            Theme.button(graphics, font, clearButton(content), translate("messages.empty"), clearButton(content).contains(mouseX, mouseY));
        }

        Area list = list(content);
        graphics.fill(list.x(), list.y(), list.right(), list.bottom(), 0xFF171B21);
        List<FormattedCharSequence> rows = rows(list.width() - 12);
        int visible = Math.max(1, (list.height() - 4) / LINE);
        scrolled = Math.clamp(scrolled, 0, Math.max(0, rows.size() - visible));
        int first = Math.max(0, rows.size() - visible - scrolled);
        for (int i = first; i < Math.min(rows.size(), first + visible); i++) {
            graphics.text(font, rows.get(i), list.x() + 4, list.y() + 3 + (i - first) * LINE, Theme.TEXT, false);
        }
        Theme.scrollbar(graphics, list, rows.size(), visible, first);

        Area toField = toField(content);
        Area textField = textField(content);
        Theme.text(graphics, font, translate("messages.to"), content.x() + 4, toField.y() + 3, Theme.MUTED);
        Theme.text(graphics, font, translate("messages.text"), content.x() + 4, textField.y() + 3, Theme.MUTED);
        drawField(graphics, toField, to, showingMail ? "" : translate("messages.everyone"), focused && writingTo);
        drawField(graphics, textField, text, "", focused && !writingTo);
        Theme.button(graphics, font, sendButton(content), translate("messages.send"), sendButton(content).contains(mouseX, mouseY));
        Theme.text(graphics, font, Theme.fit(font, status, content.width() - 8), content.x() + 4, content.bottom() - 9,
                failed ? Theme.BAD : Theme.GOOD);
    }

    @Override
    void click(Area content, double x, double y, boolean doubleClick) {
        if (tab(content, false).contains(x, y)) {
            showMail(false);
        } else if (tab(content, true).contains(x, y)) {
            showMail(true);
        } else if (showingMail && !mails.isEmpty() && clearButton(content).contains(x, y)) {
            send(ComputerRequest.Op.CLEAR_MAIL, "", "");
        } else if (toField(content).contains(x, y)) {
            writingTo = true;
        } else if (textField(content).contains(x, y)) {
            writingTo = false;
        } else if (sendButton(content).contains(x, y)) {
            submit();
        }
    }

    @Override
    void key(KeyEvent event) {
        if (event.key() == InputConstants.KEY_TAB) {
            writingTo = !writingTo;
        } else if (!event.isConfirmation()) {
            (writingTo ? to : text).key(event);
        } else if (writingTo) {
            writingTo = false;
        } else {
            submit();
        }
    }

    @Override
    void type(String typed) {
        (writingTo ? to : text).type(typed);
    }

    @Override
    void scroll(int lines) {
        scrolled -= lines;
    }
}
