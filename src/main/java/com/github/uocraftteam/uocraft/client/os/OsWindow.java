package com.github.uocraftteam.uocraft.client.os;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;

/** A window of the desktop: {@link OsScreen} moves and resizes it, subclasses draw and handle what is inside. */
abstract class OsWindow {
    static final int TITLE = 14;
    /** How close to a side the mouse takes hold of it, in and out of the window. */
    private static final int GRIP = 3;
    static final int LEFT = 1;
    static final int RIGHT = 2;
    static final int BOTTOM = 4;

    /** Something clickable drawn in the last frame. */
    private record Hit(int x, int y, int w, int h, boolean sound, Runnable action) {
    }

    final OsScreen os;
    final Component title;
    final int minWidth;
    final int minHeight;
    int x;
    int y;
    int width;
    int height;
    boolean open;
    boolean minimized;
    boolean maximized;
    private int[] restored = new int[4];
    private final List<Hit> hits = new ArrayList<>();
    protected Font font;
    protected GuiGraphicsExtractor g;
    protected int mouseX;
    protected int mouseY;
    private int flowStart;
    private int flowEnd;
    protected int flowX;
    protected int flowY;

    OsWindow(OsScreen os, String key, int x, int y, int width, int height, int minWidth, int minHeight) {
        this.os = os;
        this.title = Component.translatable("os.uocraft.app." + key);
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.minWidth = minWidth;
        this.minHeight = minHeight;
    }

    /** Keeps the window inside a desktop of that size, whatever happened to the game window. */
    final void clamp(int desktopWidth, int desktopHeight) {
        if (maximized) {
            x = y = 0;
            width = desktopWidth;
            height = desktopHeight;
            return;
        }
        width = Math.min(Math.max(width, minWidth), desktopWidth);
        height = Math.min(Math.max(height, minHeight), desktopHeight);
        x = Math.max(0, Math.min(x, desktopWidth - width));
        y = Math.max(0, Math.min(y, desktopHeight - height));
    }

    final void toggleMaximized(int desktopWidth, int desktopHeight) {
        if (maximized) {
            maximized = false;
            x = restored[0];
            y = restored[1];
            width = restored[2];
            height = restored[3];
        } else {
            restored = new int[]{x, y, width, height};
            maximized = true;
        }
        clamp(desktopWidth, desktopHeight);
    }

    /** Which sides are under the mouse, as a mask; 0 in the title bar and well inside. */
    final int edges(double px, double py) {
        if (maximized || !inside(px, py, x - GRIP, y, width + GRIP * 2, height + GRIP) || py < y + TITLE) {
            return 0;
        }
        boolean bottom = py >= y + height - GRIP;
        // Corners are easier to grab than sides
        int reach = bottom ? GRIP * 3 : GRIP - 1;
        return (px < x + reach ? LEFT : px >= x + width - reach ? RIGHT : 0) | (bottom ? BOTTOM : 0);
    }

    final void render(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, boolean focused, int held) {
        this.g = graphics;
        this.font = font;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        hits.clear();
        Draw.box(g, x, y, width, height, Draw.PANEL, focused ? Draw.ACCENT : Draw.LINE);
        g.fill(x + 1, y + 1, x + width - 1, y + TITLE, focused ? Draw.ACCENT_DARK : Draw.RAISED);
        fit(titleText(), x + 5, y + 3, width - 46, focused ? Draw.INK : Draw.DIM);
        titleButton(x + width - 13, 0xFFB3403A);
        titleButton(x + width - 25, Draw.HOVER);
        titleButton(x + width - 37, Draw.HOVER);
        Draw.text(g, font, "x", x + width - 10, y + 3, Draw.INK);
        g.outline(x + width - 22, y + 4, 5, maximized ? 5 : 7, Draw.INK);
        g.fill(x + width - 34, y + 10, x + width - 29, y + 11, Draw.INK);
        g.enableScissor(x + 1, y + TITLE, x + width - 1, y + height - 1);
        content(x + 1, y + TITLE, width - 2, height - TITLE - 1, focused);
        g.disableScissor();
        if (!maximized) {
            for (int step = 2; step <= 6; step += 2) {
                g.fill(x + width - 1 - step, y + height - 2, x + width - step, y + height - 1, Draw.DIM);
                g.fill(x + width - 2, y + height - 1 - step, x + width - 1, y + height - step, Draw.DIM);
            }
        }
        int sides = held != 0 ? held : edges(mouseX, mouseY);
        if ((sides & LEFT) != 0) {
            g.fill(x, y + TITLE, x + 2, y + height, Draw.WARNING);
        }
        if ((sides & RIGHT) != 0) {
            g.fill(x + width - 2, y + TITLE, x + width, y + height, Draw.WARNING);
        }
        if ((sides & BOTTOM) != 0) {
            g.fill(x, y + height - 2, x + width, y + height, Draw.WARNING);
        }
    }

    private void titleButton(int at, int hover) {
        g.fill(at, y + 2, at + 11, y + 13, inside(mouseX, mouseY, at, y + 2, 11, 11) ? hover : 0x40000000);
    }

    static boolean inside(double px, double py, int x, int y, int w, int h) {
        return px >= x && py >= y && px < x + w && py < y + h;
    }

    final boolean contains(double px, double py) {
        return inside(px, py, x, y, width, height);
    }

    /** Registers an area of this frame that runs {@code action} when clicked. */
    protected final boolean area(int x, int y, int w, int h, Runnable action) {
        hits.add(new Hit(x, y, w, h, false, action));
        return inside(mouseX, mouseY, x, y, w, h);
    }

    /** Text cut with dots when it does not fit; then hovering it shows all of it. */
    protected final void fit(String text, int x, int y, int width, int color) {
        if (Draw.fit(g, font, text, x, y, width, color) && inside(mouseX, mouseY, x, y - 1, width, 10)) {
            os.tooltip = text;
        }
    }

    /** A push button; returns its width. */
    protected final int button(int x, int y, Component label, Runnable action) {
        int w = buttonWidth(label);
        hits.add(new Hit(x, y, w, 12, true, action));
        g.fill(x, y, x + w, y + 12, inside(mouseX, mouseY, x, y, w, 12) ? Draw.HOVER : Draw.RAISED);
        g.text(font, label, x + 4, y + 2, Draw.INK, false);
        return w;
    }

    protected final int buttonWidth(Component label) {
        return font.width(label) + 8;
    }

    /** Starts a row of buttons that goes on in the next line when it reaches {@code end}. */
    protected final void flow(int x, int y, int end) {
        flowStart = flowX = x;
        flowY = y;
        flowEnd = end;
    }

    protected final void flowButton(Component label, Runnable action) {
        if (flowX > flowStart && flowX + buttonWidth(label) > flowEnd) {
            flowX = flowStart;
            flowY += 14;
        }
        flowX += button(flowX, flowY, label, action) + 2;
    }

    /** A one line field; clicking it runs {@code focus} and places the cursor. */
    protected final void field(int x, int y, int w, TextBuffer buffer, boolean focused, Runnable focus) {
        area(x, y, w, 13, () -> {
            focus.run();
            buffer.click(mouseX, y + 2, false);
        });
        Draw.box(g, x, y, w, 13, Draw.DEEP, focused ? Draw.ACCENT : Draw.LINE);
        buffer.render(g, font, x + 3, y + 1, w - 6, Draw.ROW, focused, Draw.INK);
    }

    void click(MouseButtonEvent event, boolean doubleClick) {
        mouseX = (int) event.x();
        mouseY = (int) event.y();
        // The last drawn is on top
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (inside(event.x(), event.y(), hit.x, hit.y, hit.w, hit.h)) {
                if (hit.sound) {
                    Minecraft.getInstance().getSoundManager()
                            .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F, 0.25F));
                }
                hit.action.run();
                return;
            }
        }
    }

    /** The mouse moves with the button held after a click inside the window. */
    void drag(double px, double py) {
    }

    String titleText() {
        return title.getString();
    }

    abstract void content(int x, int y, int w, int h, boolean focused);

    /** False to stay open, such as with unsaved changes. */
    boolean requestClose() {
        return true;
    }

    /** The window was opened or brought back. */
    void opened() {
    }

    /** Some file of the server changed. */
    void changed() {
    }

    /** The account is another one: what was shown belongs to someone else or to another server. */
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
