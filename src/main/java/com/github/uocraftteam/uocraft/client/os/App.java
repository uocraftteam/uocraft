package com.github.uocraftteam.uocraft.client.os;

/** The programs with a window. */
enum App {
    TERMINAL("terminal"),
    EDITOR("editor"),
    FILES("files"),
    MONITOR("processes");

    private final String key;

    App(String key) {
        this.key = key;
    }

    String title() {
        return Draw.text(key);
    }
}
