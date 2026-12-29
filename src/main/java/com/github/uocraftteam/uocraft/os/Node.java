package com.github.uocraftteam.uocraft.os;

import org.jspecify.annotations.Nullable;

import java.util.TreeMap;

/** A file or directory. Only {@link FileSystem} changes it. */
public final class Node {
    String owner;
    String group;
    int mode;
    long time;
    long revision;
    String content = "";
    @Nullable
    final TreeMap<String, Node> children;

    Node(boolean directory, String owner, int mode, long time, long revision) {
        this.children = directory ? new TreeMap<>() : null;
        this.owner = owner;
        this.group = owner;
        this.mode = mode;
        this.time = time;
        this.revision = revision;
    }

    public boolean isDirectory() {
        return children != null;
    }

    public String owner() {
        return owner;
    }

    public String group() {
        return group;
    }

    public int mode() {
        return mode;
    }

    public long time() {
        return time;
    }

    public long revision() {
        return revision;
    }

    public int size() {
        return children == null ? content.length() : children.size();
    }

    /** As the first column of ls -l, such as "drwxr-xr-x". */
    public String permissions() {
        StringBuilder text = new StringBuilder(isDirectory() ? "d" : "-");
        for (int bit = 8; bit >= 0; bit--) {
            text.append((mode & 1 << bit) != 0 ? "rwx".charAt(2 - bit % 3) : '-');
        }
        if ((mode & FileSystem.STICKY) != 0) {
            text.setCharAt(9, (mode & 1) != 0 ? 't' : 'T');
        }
        return text.toString();
    }
}
