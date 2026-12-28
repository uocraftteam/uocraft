package com.github.uocraftteam.uocraft.client.os;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** A window of the desktop: its frame is handled by {@link OsScreen}, subclasses draw and handle what is inside. */
abstract class OsWindow {
    static final int TITLE = 14;

    /** Something clickable drawn in the last frame. */
    private record Hit(int x, int y, int w, int h, Runnable action) {
    }

    final OsScreen os;
    final Component title;
    int x;
    int y;
    int width;
    int height;
    boolean open;
    boolean minimized;
    private final List<Hit> hits = new ArrayList<>();
    protected Font font;
    protected GuiGraphicsExtractor g;
    private int mouseX;
    private int mouseY;

    OsWindow(OsScreen os, String key, int x, int y, int width, int height) {
        this.os = os;
        this.title = Component.translatable("os.uocraft.app." + key);
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    final void render(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, boolean focused) {
        this.g = graphics;
        this.font = font;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        hits.clear();
        Draw.box(g, x, y, width, height, Draw.PANEL, focused ? Draw.ACCENT : Draw.LINE);
        g.fill(x + 1, y + 1, x + width - 1, y + TITLE, focused ? Draw.ACCENT_DARK : Draw.RAISED);
        Draw.fit(g, font, titleText(), x + 5, y + 3, width - 34, focused ? Draw.INK : Draw.DIM);
        boolean overClose = inside(mouseX, mouseY, x + width - 13, y + 2, 11, 11);
        boolean overMinimize = inside(mouseX, mouseY, x + width - 25, y + 2, 11, 11);
        g.fill(x + width - 13, y + 2, x + width - 2, y + 13, overClose ? 0xFFB3403A : 0x40000000);
        g.fill(x + width - 25, y + 2, x + width - 14, y + 13, overMinimize ? Draw.HOVER : 0x40000000);
        Draw.text(g, font, "x", x + width - 10, y + 3, Draw.INK);
        g.fill(x + width - 22, y + 10, x + width - 17, y + 11, Draw.INK);
        g.enableScissor(x + 1, y + TITLE, x + width - 1, y + height - 1);
        content(x + 1, y + TITLE, width - 2, height - TITLE - 1, focused);
        g.disableScissor();
    }

    static boolean inside(double px, double py, int x, int y, int w, int h) {
        return px >= x && py >= y && px < x + w && py < y + h;
    }

    final boolean contains(double px, double py) {
        return inside(px, py, x, y, width, height);
    }

    /** Registers an area of this frame that runs {@code action} when clicked. */
    protected final boolean area(int x, int y, int w, int h, Runnable action) {
        hits.add(new Hit(x, y, w, h, action));
        return inside(mouseX, mouseY, x, y, w, h);
    }

    /** A push button; returns its width. */
    protected final int button(int x, int y, Component label, Runnable action) {
        int w = font.width(label) + 8;
        boolean over = area(x, y, w, 12, action);
        g.fill(x, y, x + w, y + 12, over ? Draw.HOVER : Draw.RAISED);
        g.text(font, label, x + 4, y + 2, Draw.INK, false);
        return w;
    }

    protected final int buttonWidth(Component label) {
        return font.width(label) + 8;
    }

    /** A one line field; clicking it runs {@code focus}. */
    protected final void field(int x, int y, int w, TextBuffer buffer, boolean focused, Runnable focus) {
        area(x, y, w, 13, focus);
        Draw.box(g, x, y, w, 13, Draw.DEEP, focused ? Draw.ACCENT : Draw.LINE);
        buffer.render(g, font, x + 3, y + 1, w - 6, Draw.ROW, focused, Draw.INK);
    }

    void click(double px, double py, boolean doubleClick) {
        // The last drawn is on top
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (inside(px, py, hit.x, hit.y, hit.w, hit.h)) {
                hit.action.run();
                return;
            }
        }
    }

    String titleText() {
        return title.getString();
    }

    abstract void content(int x, int y, int w, int h, boolean focused);

    /** The window was opened or brought back. */
    void opened() {
    }

    /** Some file of the server changed. */
    void changed() {
    }

    /** The server logged this session in again: what was shown may be of another server. */
    void reset() {
    }

    boolean key(KeyEvent event) {
        return false;
    }

    void type(CharacterEvent event) {
    }

    void scroll(double px, double py, int rows) {
    }
}
