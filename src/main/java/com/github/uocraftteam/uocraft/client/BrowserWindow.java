package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/** Shows the pages that the computers of the network publish. */
final class BrowserWindow extends OsWindow {
    private static final String HOME = "about:home";
    private static final int MAX_HISTORY = 30;

    private final TextField address = new TextField(200);
    private final List<String> history = new ArrayList<>();
    private final List<String> source = new ArrayList<>();
    private String current = HOME;
    private String error = "";
    private int scrolled;

    BrowserWindow(OsScreen os) {
        super(os, Icon.BROWSER, "browser", 250, 150);
        load(HOME);
    }

    void visit(String url) {
        if (!url.equals(current)) {
            history.add(current);
            if (history.size() > MAX_HISTORY) {
                history.removeFirst();
            }
        }
        load(url);
    }

    private void load(String url) {
        current = url;
        address.set(url);
        scrolled = 0;
        error = "";
        source.clear();
        source.add(translate("loading"));
        if (url.equals(HOME)) {
            send(ComputerRequest.Op.NETWORK, "", "");
        } else {
            send(ComputerRequest.Op.PAGE, url, "");
        }
    }

    @Override
    void receive(ComputerReply reply) {
        if (reply.kind() == ComputerReply.Kind.NETWORK && current.equals(HOME)) {
            source.clear();
            source.add("# " + translate("home.title"));
            if (!reply.error().isEmpty()) {
                source.add(translate("page." + reply.error()));
            }
            int before = source.size();
            for (String line : reply.lines()) {
                String[] parts = line.split("\t", -1);
                if (parts[4].contains("web,")) {
                    source.add("- [" + parts[1] + "](" + parts[1] + "/)  " + parts[0]);
                }
            }
            if (source.size() == before) {
                source.add(translate("home.empty"));
            }
        } else if (reply.kind() == ComputerReply.Kind.PAGE && !current.equals(HOME)) {
            current = reply.title();
            address.set(current);
            source.clear();
            error = reply.error();
            source.addAll(reply.lines());
        }
    }

    private Area backButton(Area content) {
        return new Area(content.x() + 2, content.y() + 2, 14, Theme.BUTTON);
    }

    private Area homeButton(Area content) {
        return new Area(content.x() + 18, content.y() + 2, 34, Theme.BUTTON);
    }

    private Area addressArea(Area content) {
        return new Area(content.x() + 54, content.y() + 2, content.width() - 56, Theme.BUTTON);
    }

    private Area body(Area content) {
        return new Area(content.x(), content.y() + 16, content.width(), content.height() - 16);
    }

    private Markup.Page page(Area body) {
        String host = current.startsWith("http://") ? current.substring(7).split("/", 2)[0] : "localhost";
        return Markup.layout(font, source, host, body.width() - 10);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        Theme.button(graphics, font, backButton(content), "<", backButton(content).contains(mouseX, mouseY));
        Theme.button(graphics, font, homeButton(content), translate("home"), homeButton(content).contains(mouseX, mouseY));
        Area field = addressArea(content);
        graphics.fill(field.x(), field.y(), field.right(), field.bottom(), Theme.PANEL);
        address.draw(graphics, font, "", field.x() + 3, field.y() + 2, field.width() - 6, focused);

        Area body = body(content);
        graphics.fill(body.x(), body.y(), body.right(), body.bottom(), 0xFF141920);
        graphics.enableScissor(body.x(), body.y(), body.right(), body.bottom());
        if (!error.isEmpty()) {
            Theme.text(graphics, font, translate("page.error"), body.x() + 5, body.y() + 5, Theme.BAD);
            graphics.textWithWordWrap(font, net.minecraft.network.chat.Component.literal(translate("page." + error)),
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
        if (backButton(content).contains(x, y)) {
            if (!history.isEmpty()) {
                load(history.removeLast());
            }
        } else if (homeButton(content).contains(x, y)) {
            visit(HOME);
        } else if (body(content).contains(x, y) && error.isEmpty()) {
            Area body = body(content);
            for (Markup.Piece piece : page(body).pieces()) {
                Area area = new Area(body.x() + 5 + piece.x(), body.y() + 4 + piece.y() - scrolled, font.width(piece.text()), LINE);
                if (piece.link() != null && area.contains(x, y)) {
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
            visit(url.isEmpty() || url.equals(HOME) ? HOME : url.startsWith("http://") ? url : "http://" + url);
        } else {
            address.key(event);
        }
    }

    @Override
    void type(String text) {
        if (address.value().equals(HOME)) {
            address.set("");
        }
        address.type(text);
    }

    @Override
    void scroll(int lines) {
        scrolled += lines * LINE;
    }
}
