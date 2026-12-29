package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Shows the pages that the computers of the network publish. */
final class BrowserWindow extends OsWindow {
    static final String HOME = "http://gateway/";
    private static final String BOOKMARKS = "about:bookmarks";
    private static final int MAX_HISTORY = 30;

    private final TextField address = new TextField(200);
    private final List<String> back = new ArrayList<>();
    private final List<String> forward = new ArrayList<>();
    private final List<String> source = new ArrayList<>();
    private final List<String> bookmarks = new ArrayList<>();
    private String current = HOME;
    private String error = "";
    private int scrolled;

    BrowserWindow(OsScreen os) {
        super(os, Program.BROWSER);
        send(ComputerRequest.Op.BOOKMARKS, "", "");
        load(HOME);
    }

    @Override
    Object save() {
        return current;
    }

    @Override
    void restore(Object state) {
        load((String) state);
    }

    void visit(String url) {
        if (!url.equals(current)) {
            push(back, current);
            forward.clear();
        }
        load(url);
    }

    private static void push(List<String> history, String url) {
        history.add(url);
        if (history.size() > MAX_HISTORY) {
            history.removeFirst();
        }
    }

    private void move(List<String> from, List<String> to) {
        if (!from.isEmpty()) {
            push(to, current);
            load(from.removeLast());
        }
    }

    private void load(String url) {
        current = url;
        address.set(url);
        scrolled = 0;
        error = "";
        source.clear();
        source.add(translate("loading"));
        if (url.equals(BOOKMARKS)) {
            send(ComputerRequest.Op.BOOKMARKS, "", "");
        } else {
            send(ComputerRequest.Op.PAGE, url, "");
        }
    }

    @Override
    void receive(ComputerReply reply) {
        if (reply.kind() == ComputerReply.Kind.BOOKMARKS) {
            bookmarks.clear();
            bookmarks.addAll(reply.lines());
            if (current.equals(BOOKMARKS)) {
                source.clear();
                source.add("# " + translate("bookmarks"));
                bookmarks.forEach(url -> source.add("- [" + url + "](" + url + ")"));
                if (bookmarks.isEmpty()) {
                    source.add(translate("no_bookmarks"));
                }
            }
        } else if (reply.kind() == ComputerReply.Kind.PAGE && !current.equals(BOOKMARKS)) {
            current = reply.title();
            address.set(current);
            source.clear();
            error = reply.error();
            if (current.equals(HOME)) {
                source.add("# " + translate("home.title"));
                if (reply.lines().isEmpty() && error.isEmpty()) {
                    source.add(translate("home.empty"));
                }
            }
            source.addAll(reply.lines());
        }
    }

    private Area tool(Area content, int index) {
        return new Area(content.x() + 2 + index * 14, content.y() + 2, 12, Theme.BUTTON);
    }

    private Area starButton(Area content) {
        return new Area(content.right() - 14, content.y() + 2, 12, Theme.BUTTON);
    }

    private Area addressArea(Area content) {
        return new Area(content.x() + 44, content.y() + 2, content.width() - 60, Theme.BUTTON);
    }

    private Area link(Area content, int index) {
        // The last label is the longest one, so it gets more room
        int width = (content.width() - 4) / 7;
        return new Area(content.x() + 2 + index * 2 * width, content.y() + 16, (index < 2 ? 2 : 3) * width - 2, Theme.BUTTON);
    }

    private Area body(Area content) {
        return new Area(content.x(), content.y() + 30, content.width(), content.height() - 30);
    }

    private Markup.Page page(Area body) {
        String host = current.startsWith("http://") ? current.substring(7).split("/", 2)[0] : "localhost";
        return Markup.layout(font, source, host, body.width() - 10);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        Theme.button(graphics, font, tool(content, 0), "<", mouseX, mouseY);
        Theme.button(graphics, font, tool(content, 1), ">", mouseX, mouseY);
        Theme.button(graphics, font, tool(content, 2), "↻", mouseX, mouseY);
        Theme.button(graphics, font, starButton(content), bookmarks.contains(current) ? "★" : "☆", mouseX, mouseY);
        Area field = addressArea(content);
        graphics.fill(field.x(), field.y(), field.right(), field.bottom(), Theme.PANEL);
        address.draw(graphics, font, "", field.x() + 3, field.y() + 2, field.width() - 6, focused);
        Theme.button(graphics, font, link(content, 0), translate("home"), mouseX, mouseY);
        Theme.button(graphics, font, link(content, 1), translate("bookmarks"), mouseX, mouseY);
        Theme.button(graphics, font, link(content, 2), translate("edit_web"), mouseX, mouseY);

        Area body = body(content);
        graphics.fill(body.x(), body.y(), body.right(), body.bottom(), 0xFF141920);
        graphics.enableScissor(body.x(), body.y(), body.right(), body.bottom());
        if (!error.isEmpty()) {
            Theme.label(graphics, font, translate("page.error"), body.x() + 5, body.y() + 5, body.width() - 10, Theme.BAD, mouseX, mouseY);
            graphics.textWithWordWrap(font, Component.literal(translate("page." + error)),
                    body.x() + 5, body.y() + 18, body.width() - 10, Theme.TEXT, false);
        } else {
            Markup.Page page = page(body);
            scrolled = Math.clamp(scrolled, 0, Math.max(0, page.height() + 8 - body.height()));
            List<Markup.Piece> pieces = page.pieces();
            for (int i = 0; i < pieces.size(); i++) {
                Markup.Piece piece = pieces.get(i);
                int x = body.x() + 5 + piece.x();
                int y = body.y() + 4 + piece.y() - scrolled;
                Theme.text(graphics, font, piece.text(), x, y, piece.color());
                if (piece.link() != null) {
                    // The space between two words of a link is underlined too
                    boolean goesOn = i + 1 < pieces.size() && piece.link().equals(pieces.get(i + 1).link())
                            && pieces.get(i + 1).y() == piece.y();
                    String underlined = goesOn ? piece.text() : piece.text().stripTrailing();
                    graphics.fill(x, y + 9, x + font.width(underlined), y + 10, piece.color());
                }
            }
        }
        graphics.disableScissor();
    }

    @Override
    void click(Area content, double x, double y, boolean doubleClick) {
        if (hit(tool(content, 0), x, y)) {
            move(back, forward);
        } else if (hit(tool(content, 1), x, y)) {
            move(forward, back);
        } else if (hit(tool(content, 2), x, y)) {
            load(current);
        } else if (hit(starButton(content), x, y)) {
            if (!current.equals(BOOKMARKS)) {
                send(ComputerRequest.Op.BOOKMARK, current, "");
            }
        } else if (hit(link(content, 0), x, y)) {
            visit(HOME);
        } else if (hit(link(content, 1), x, y)) {
            visit(BOOKMARKS);
        } else if (hit(link(content, 2), x, y)) {
            os.edit(ComputerBlockEntity.WEB_ROOT + "/index.html");
        } else if (body(content).contains(x, y) && error.isEmpty()) {
            Area body = body(content);
            for (Markup.Piece piece : page(body).pieces()) {
                Area area = new Area(body.x() + 5 + piece.x(), body.y() + 4 + piece.y() - scrolled, font.width(piece.text()), LINE);
                if (piece.link() != null && area.contains(x, y)) {
                    os.clickSound();
                    visit(piece.link());
                    return;
                }
            }
        }
    }

    @Override
    void key(KeyEvent event) {
        if (event.isConfirmation()) {
            String url = address.value().strip();
            visit(url.isEmpty() ? HOME : url.equals(BOOKMARKS) || url.startsWith("http://") ? url : "http://" + url);
        } else {
            address.key(event);
        }
    }

    @Override
    void type(String text) {
        address.type(text);
    }

    @Override
    void scroll(int lines) {
        scrolled += lines * LINE;
    }
}
