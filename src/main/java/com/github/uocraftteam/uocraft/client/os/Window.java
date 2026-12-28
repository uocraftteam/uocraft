package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.network.ComputerReplyPayload;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

/** A window of the desktop: the frame is common, each program draws its inside. */
abstract class Window {
    static final int TITLE_HEIGHT = 13;

    final Desktop desktop;
    final App app;
    int x;
    int y;
    int width;
    int height;
    boolean maximized;

    Window(Desktop desktop, App app, int width, int height) {
        this.desktop = desktop;
        this.app = app;
        this.width = width;
        this.height = height;
    }

    String title() {
        return app.title();
    }

    final int contentX() {
        return x + 1;
    }

    final int contentY() {
        return y + TITLE_HEIGHT;
    }

    final int contentWidth() {
        return width - 2;
    }

    final int contentHeight() {
        return height - TITLE_HEIGHT - 1;
    }

    final void draw(GuiGraphicsExtractor graphics, Font font, boolean focused, int mouseX, int mouseY) {
        graphics.fill(x + 3, y + 3, x + width + 3, y + height + 3, 0x50000000); // Shadow
        graphics.fill(x, y, x + width, y + height, Draw.BORDER);
        graphics.fill(x + 1, y + 1, x + width - 1, y + TITLE_HEIGHT, focused ? Draw.TITLE : Draw.TITLE_IDLE);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 2, 0x30FFFFFF);
        graphics.fill(contentX(), contentY(), contentX() + contentWidth(), contentY() + contentHeight(), Draw.WINDOW);
        Draw.icon(graphics, app, x + 2, y + 1);
        graphics.text(font, Draw.fit(font, title(), width - 44), x + 17, y + 3, Draw.LIGHT, false);

        int close = x + width - 12;
        int maximize = close - 12;
        graphics.fill(close, y + 2, close + 10, y + 12,
                Draw.inside(mouseX, mouseY, close, y + 2, 10, 10) ? Draw.DANGER : 0x60000000);
        for (int i = 0; i < 6; i++) {
            graphics.fill(close + 2 + i, y + 4 + i, close + 3 + i, y + 5 + i, Draw.LIGHT);
            graphics.fill(close + 7 - i, y + 4 + i, close + 8 - i, y + 5 + i, Draw.LIGHT);
        }
        graphics.fill(maximize, y + 2, maximize + 10, y + 12,
                Draw.inside(mouseX, mouseY, maximize, y + 2, 10, 10) ? 0x60FFFFFF : 0x60000000);
        graphics.outline(maximize + 2, y + 4, 6, 6, Draw.LIGHT);

        graphics.enableScissor(contentX(), contentY(), contentX() + contentWidth(), contentY() + contentHeight());
        drawContent(graphics, font, focused, mouseX, mouseY);
        graphics.disableScissor();
    }

    abstract void drawContent(GuiGraphicsExtractor graphics, Font font, boolean focused, int mouseX, int mouseY);

    void click(Font font, double mouseX, double mouseY, boolean doubleClick) {
    }

    void scroll(double amount) {
    }

    void key(KeyEvent event) {
    }

    void type(String text) {
    }

    void reply(ComputerReplyPayload reply) {
    }

    /** Twenty times a second while the screen is open. */
    void tick() {
    }

    /** Asked when the player wants to close it. */
    boolean mayClose() {
        return true;
    }

    /** The player closed the window. */
    void closed() {
    }
}
