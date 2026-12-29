package com.github.uocraftteam.uocraft.client.os;

/** The programs with a window. */
enum App {
    TERMINAL("terminal", 120, 60),
    EDITOR("editor", 150, 90),
    FILES("files", 150, 100),
    MONITOR("processes", 150, 80),
    PACKAGES("programs", 160, 110);

    private final String key;
    final int minWidth;
    final int minHeight;

    App(String key, int minWidth, int minHeight) {
        this.key = key;
        this.minWidth = minWidth;
        this.minHeight = minHeight;
    }

    String title() {
        return Draw.text(key);
    }
}
