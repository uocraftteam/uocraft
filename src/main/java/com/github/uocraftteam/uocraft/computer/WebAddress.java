package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/** An address of the web of the local network, such as "http://pc-1a2b/notes.html". */
public record WebAddress(String host, String path) {
    public static @Nullable WebAddress parse(String url) {
        String rest = url.strip();
        if (rest.startsWith("http://")) {
            rest = rest.substring(7);
        }
        int slash = rest.indexOf('/');
        String host = (slash < 0 ? rest : rest.substring(0, slash)).toLowerCase(Locale.ROOT);
        if (!host.matches("[a-z0-9.-]{1,32}")) {
            return null;
        }
        return new WebAddress(host, VirtualFileSystem.normalize("/", slash < 0 ? "" : rest.substring(slash)));
    }

    /** The file served, which never is outside the web directory. */
    public @Nullable String file() {
        return path.equals("/") ? ComputerBlockEntity.WEB_ROOT + "/index.html" : ComputerBlockEntity.WEB_ROOT + path;
    }

    @Override
    public String toString() {
        return "http://" + host + path;
    }
}
