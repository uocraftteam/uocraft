package com.github.uocraftteam.uocraft.client;

import java.util.function.Function;

/** The programs of the desktop. */
enum Program {
    TERMINAL(Icon.TERMINAL, "terminal", 336, 160, 150, 70, TerminalWindow::new),
    FILES(Icon.FILES, "files", 270, 160, 170, 100, FilesWindow::new),
    EDITOR(Icon.EDITOR, "editor", 250, 150, 160, 70, EditorWindow::new),
    BROWSER(Icon.BROWSER, "browser", 260, 160, 170, 90, BrowserWindow::new),
    NETWORK(Icon.NETWORK, "network", 250, 150, 150, 90, NetworkWindow::new),
    CHAT(Icon.CHAT, "chat", 260, 140, 180, 80, ChatWindow::new);

    final Icon icon;
    final String key;
    final int width;
    final int height;
    final int minWidth;
    final int minHeight;
    private final Function<OsScreen, OsWindow> factory;

    Program(Icon icon, String key, int width, int height, int minWidth, int minHeight, Function<OsScreen, OsWindow> factory) {
        this.icon = icon;
        this.key = key;
        this.width = width;
        this.height = height;
        this.minWidth = minWidth;
        this.minHeight = minHeight;
        this.factory = factory;
    }

    OsWindow create(OsScreen os) {
        return factory.apply(os);
    }
}
