package com.github.uocraftteam.uocraft.computer;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * The disk of a computer as one user sees it: with their permissions, and with the read-only part that every system
 * has. Paths are absolute and normalized, see {@link #resolve}. Errors carry only the reason, such as
 * "Permission denied".
 */
public final class UserFiles {
    public static final String HOME = VirtualFileSystem.HOME;
    /** Swallows what is written and is always empty. */
    public static final String NULL_DEVICE = "/dev/null";
    private static final String TMP = "/tmp";
    /** The system needs them, so not even the owner can take them away. */
    private static final List<String> ESSENTIAL = List.of("/home", HOME, "/etc", TMP);

    /** The same for every computer, so it is not part of the disk. Directories have a null content. */
    private static final TreeMap<String, @Nullable String> SYSTEM = new TreeMap<>();

    static {
        for (String directory : List.of("/dev", "/usr", "/usr/share", Examples.DIRECTORY)) {
            SYSTEM.put(directory, null);
        }
        SYSTEM.put(NULL_DEVICE, "");
        Examples.install(SYSTEM);
    }

    private interface Action {
        void run() throws FsException;
    }

    private final Machine machine;
    private final User user;

    public UserFiles(Machine machine, User user) {
        this.machine = machine;
        this.user = user;
    }

    private VirtualFileSystem disk() {
        return machine.disk();
    }

    /** Joins {@code path} to the directory {@code cwd}, solving {@code .}, {@code ..} and {@code ~}. */
    public static String resolve(String cwd, String path) {
        if (path.isEmpty()) {
            throw new ShellError("No such file or directory");
        }
        if (path.equals("~") || path.startsWith("~/")) {
            path = HOME + path.substring(1);
        }
        return VirtualFileSystem.normalize(cwd, path);
    }

    /** Part of the system itself. */
    public static boolean isReadOnly(String path) {
        return VirtualFileSystem.isWithin(path, "/usr") || VirtualFileSystem.isWithin(path, "/dev");
    }

    /** Where whoever is not the owner of the computer can write. */
    public static boolean isShared(String path) {
        return VirtualFileSystem.isWithin(path, HOME) || VirtualFileSystem.isWithin(path, TMP);
    }

    private void checkWritable(String path) {
        if (isReadOnly(path)) {
            throw new ShellError("Read-only file system");
        }
        if (!machine.isAdmin(user) && (!isShared(path) || path.equals(HOME) || path.equals(TMP))) {
            throw new ShellError("Permission denied");
        }
    }

    private void change(Action action) {
        try {
            action.run();
        } catch (FsException e) {
            throw new ShellError(e.getMessage());
        }
        machine.diskChanged();
    }

    public boolean exists(String path) {
        return SYSTEM.containsKey(path) || disk().exists(path);
    }

    public boolean isDirectory(String path) {
        return SYSTEM.containsKey(path) ? SYSTEM.get(path) == null : disk().isDirectory(path);
    }

    public boolean isFile(String path) {
        return exists(path) && !isDirectory(path);
    }

    public String read(String path) {
        String system = SYSTEM.get(path);
        if (system != null) {
            return system;
        }
        try {
            if (SYSTEM.containsKey(path)) {
                throw new FsException("Is a directory");
            }
            return disk().read(path);
        } catch (FsException e) {
            throw new ShellError(e.getMessage());
        }
    }

    /** Names of what is inside a directory, sorted. */
    public List<String> list(String directory) {
        Stream<String> system = SYSTEM.keySet().stream()
                .filter(path -> VirtualFileSystem.parent(path).equals(directory))
                .map(VirtualFileSystem::name);
        if (SYSTEM.containsKey(directory)) {
            if (SYSTEM.get(directory) != null) {
                throw new ShellError("Not a directory");
            }
            return system.sorted().toList();
        }
        try {
            return Stream.concat(system, disk().list(directory).stream()).distinct().sorted().toList();
        } catch (FsException e) {
            throw new ShellError(e.getMessage());
        }
    }

    public void write(String path, String content) {
        write(path, content, false);
    }

    public void append(String path, String content) {
        write(path, content, true);
    }

    private void write(String path, String content, boolean append) {
        if (!path.equals(NULL_DEVICE)) {
            checkWritable(path);
            change(() -> disk().write(path, content, append));
        }
    }

    public void mkdir(String path, boolean parents) {
        if (parents && isDirectory(path)) {
            return;
        }
        checkWritable(path);
        change(() -> disk().mkdir(path, parents));
    }

    public void remove(String path, boolean recursive) {
        if (exists(path)) {
            checkRemovable(path);
        }
        change(() -> disk().remove(path, recursive));
    }

    private void checkRemovable(String path) {
        checkWritable(path);
        if (ESSENTIAL.contains(path)) {
            throw new ShellError("Operation not permitted");
        }
    }

    public void copy(String from, String to) {
        checkWritable(to);
        if (!isReadOnly(from)) {
            change(() -> disk().copy(from, to));
        } else if (isDirectory(from)) {
            mkdir(to, false);
            list(from).forEach(name -> copy(from + "/" + name, to + "/" + name));
        } else {
            write(to, read(from));
        }
    }

    public void move(String from, String to) {
        if (exists(from)) {
            checkRemovable(from);
        }
        checkWritable(to);
        change(() -> disk().move(from, to));
    }
}
