package com.github.uocraftteam.uocraft.client;

/** A rectangle of the screen. */
record Area(int x, int y, int width, int height) {
    static final Area NONE = new Area(0, 0, 0, 0);

    int right() {
        return x + width;
    }

    int bottom() {
        return y + height;
    }

    boolean contains(double px, double py) {
        return px >= x && px < right() && py >= y && py < bottom();
    }
}
