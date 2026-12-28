package com.github.uocraftteam.uocraft.os.fs;

import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.ShellError;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The disk of a simulated computer, kept in memory. Paths given to these methods are absolute and normalized,
 * see {@link #resolve}. Errors carry only the reason, such as "No such file or directory".
 */
public final class FileSystem {
    public static final String HOME = "/home/student";
    private static final String SYSTEM = "/usr";
    /** Swallows what is written and is always empty. */
    public static final String NULL_DEVICE = "/dev/null";

    /** Every path with its content, or a null content for directories. */
    private final TreeMap<String, @Nullable String> nodes = new TreeMap<>();
    private int userNodes;
    private int userSize;
    private Runnable onChange = () -> {
    };

    public FileSystem() {
        for (String directory : new String[]{"/", "/home", HOME, "/etc", "/tmp", SYSTEM, "/usr/share", "/usr/share/examples", "/dev"}) {
            nodes.put(directory, null);
        }
        nodes.put("/etc/rc.local", "#!/bin/sh\n# Commands written here run when the computer starts.\n");
        userNodes = 1;
        userSize = nodes.get("/etc/rc.local").length();
        nodes.put(NULL_DEVICE, "");
        Examples.install(nodes);
    }

    public void onChange(Runnable listener) {
        this.onChange = listener;
    }

    /** Joins {@code path} to the directory {@code cwd}, solving {@code .}, {@code ..} and {@code ~}. */
    public static String resolve(String cwd, String path) {
        if (path.isEmpty()) {
            throw new ShellError("No such file or directory");
        }
        if (path.equals("~") || path.startsWith("~/")) {
            path = HOME + path.substring(1);
        }
        List<String> parts = new ArrayList<>();
        for (String part : ((path.startsWith("/") ? "" : cwd) + "/" + path).split("/")) {
            if (part.equals("..")) {
                if (!parts.isEmpty()) {
                    parts.removeLast();
                }
            } else if (!part.isEmpty() && !part.equals(".")) {
                parts.add(part);
                if (parts.size() > Limits.MAX_PATH_DEPTH) {
                    throw new ShellError("File name too long");
                }
            }
        }
        return "/" + String.join("/", parts);
    }

    public static String parent(String path) {
        int slash = path.lastIndexOf('/');
        return slash <= 0 ? "/" : path.substring(0, slash);
    }

    public static String name(String path) {
        return path.equals("/") ? "/" : path.substring(path.lastIndexOf('/') + 1);
    }

    public boolean exists(String path) {
        return nodes.containsKey(path);
    }

    public boolean isDirectory(String path) {
        return nodes.containsKey(path) && nodes.get(path) == null;
    }

    public boolean isFile(String path) {
        return nodes.get(path) != null;
    }

    public String read(String path) {
        String content = nodes.get(path);
        if (content == null) {
            throw new ShellError(nodes.containsKey(path) ? "Is a directory" : "No such file or directory");
        }
        return content;
    }

    /** Names of what is inside a directory, sorted. */
    public List<String> list(String directory) {
        if (!isDirectory(directory)) {
            throw new ShellError(exists(directory) ? "Not a directory" : "No such file or directory");
        }
        String prefix = directory.equals("/") ? "/" : directory + "/";
        List<String> names = new ArrayList<>();
        for (String path : nodes.tailMap(prefix, false).keySet()) {
            if (!path.startsWith(prefix)) {
                break;
            }
            if (path.indexOf('/', prefix.length()) < 0) {
                names.add(path.substring(prefix.length()));
            }
        }
        return names;
    }

    public static boolean isReadOnly(String path) {
        return path.equals(SYSTEM) || path.startsWith(SYSTEM + "/") || path.equals("/dev") || path.startsWith("/dev/");
    }

    private void checkWritable(String path) {
        if (isReadOnly(path)) {
            throw new ShellError("Read-only file system");
        }
    }

    private void checkNewNode(String path) {
        String parent = parent(path);
        if (!isDirectory(parent)) {
            throw new ShellError(exists(parent) ? "Not a directory" : "No such file or directory");
        }
        if (!name(path).matches("[A-Za-z0-9._+-]{1," + Limits.MAX_NAME + "}")) {
            throw new ShellError("Invalid file name");
        }
        if (userNodes >= Limits.MAX_FILES) {
            throw new ShellError("No space left on device");
        }
    }

    public void write(String path, String content) {
        if (path.equals(NULL_DEVICE)) {
            return;
        }
        checkWritable(path);
        if (isDirectory(path)) {
            throw new ShellError("Is a directory");
        }
        String old = nodes.get(path);
        if (old == null) {
            checkNewNode(path);
        }
        int size = userSize - (old == null ? 0 : old.length()) + content.length();
        if (content.length() > Limits.MAX_FILE_SIZE) {
            throw new ShellError("File too large");
        }
        if (size > Limits.MAX_DISK_SIZE) {
            throw new ShellError("No space left on device");
        }
        userNodes += old == null ? 1 : 0;
        userSize = size;
        nodes.put(path, content);
        onChange.run();
    }

    public void append(String path, String content) {
        String old = nodes.get(path);
        // Checked before joining, so that a loop cannot make big strings
        if (old != null && old.length() + content.length() > Limits.MAX_FILE_SIZE) {
            throw new ShellError("File too large");
        }
        write(path, old == null ? content : old + content);
    }

    public void mkdir(String path) {
        checkWritable(path);
        if (exists(path)) {
            throw new ShellError("File exists");
        }
        checkNewNode(path);
        userNodes++;
        nodes.put(path, null);
        onChange.run();
    }

    /** Removes a file or an empty directory. */
    public void remove(String path) {
        checkWritable(path);
        if (path.equals("/") || path.equals("/home") || path.equals(HOME) || path.equals("/etc") || path.equals("/tmp")) {
            throw new ShellError("Operation not permitted");
        }
        if (isDirectory(path) && !list(path).isEmpty()) {
            throw new ShellError("Directory not empty");
        }
        if (!exists(path)) {
            throw new ShellError("No such file or directory");
        }
        String old = nodes.remove(path);
        userNodes--;
        userSize -= old == null ? 0 : old.length();
        onChange.run();
    }

    /** What is saved with the world: the writable part, with directories ending in a slash. */
    public Map<String, String> save() {
        Map<String, String> saved = new LinkedHashMap<>();
        nodes.forEach((path, content) -> {
            if (!path.equals("/") && !isReadOnly(path)) {
                saved.put(content == null ? path + "/" : path, content == null ? "" : content);
            }
        });
        return saved;
    }

    public void load(Map<String, String> saved) {
        nodes.keySet().removeIf(path -> nodes.get(path) != null && !isReadOnly(path));
        userNodes = 0;
        userSize = 0;
        // Sorted, so that directories come before what they contain
        new TreeMap<>(saved).forEach((key, content) -> {
            boolean directory = key.endsWith("/");
            String path = directory ? key.substring(0, key.length() - 1) : key;
            if (isReadOnly(path) || directory && nodes.containsKey(path)) {
                return;
            }
            nodes.put(path, directory ? null : content);
            userNodes++;
            userSize += directory ? 0 : content.length();
        });
    }
}
