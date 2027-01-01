package com.github.uocraftteam.uocraft.computer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The simulated disk of a computer. It only lives in memory and in the world save: it never touches real files.
 * Every path taken here is absolute and normalized, see {@link #normalize}.
 */
public final class VirtualFileSystem {
    public static final int MAX_FILE_CHARS = 4096;
    /** Files and directories together, not counting the root. */
    public static final int MAX_NODES = 128;
    /** Characters of all the files together. */
    public static final int MAX_TOTAL_CHARS = 32768;
    public static final int MAX_NAME_LENGTH = 32;
    public static final int MAX_DEPTH = 8;
    public static final String HOME = "/home/user";

    private static final Codec<VirtualFileSystem> RAW_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.listOf().fieldOf("dirs").forGetter(VirtualFileSystem::directories),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("files").forGetter(VirtualFileSystem::files)
    ).apply(instance, VirtualFileSystem::load));
    public static final Codec<VirtualFileSystem> CODEC = RAW_CODEC;

    /** Path to content. A directory has a null content. The root is not stored. */
    private final TreeMap<String, String> nodes = new TreeMap<>();

    private List<String> directories() {
        return nodes.entrySet().stream().filter(node -> node.getValue() == null).map(Map.Entry::getKey).toList();
    }

    private Map<String, String> files() {
        Map<String, String> files = new LinkedHashMap<>();
        nodes.forEach((path, content) -> {
            if (content != null) {
                files.put(path, content);
            }
        });
        return files;
    }

    /** Rebuilds a saved disk, leaving out whatever does not respect the limits. */
    private static VirtualFileSystem load(List<String> directories, Map<String, String> files) {
        VirtualFileSystem disk = new VirtualFileSystem();
        for (String path : new ArrayList<>(directories).stream().sorted().toList()) {
            try {
                disk.mkdir(normalize("/", path), true);
            } catch (FsException ignored) {
                // Broken entry of a damaged or edited save
            }
        }
        new TreeMap<>(files).forEach((path, content) -> {
            try {
                disk.write(normalize("/", path), content, false);
            } catch (FsException ignored) {
                // Same as above
            }
        });
        return disk;
    }

    /** Turns a path typed by a user into an absolute one without ".", ".." or repeated slashes. */
    public static String normalize(String cwd, String path) {
        String full = path.startsWith("/") ? path : cwd + "/" + path;
        List<String> parts = new ArrayList<>();
        for (String part : full.split("/")) {
            if (part.equals("..")) {
                if (!parts.isEmpty()) {
                    parts.removeLast();
                }
            } else if (!part.isEmpty() && !part.equals(".")) {
                parts.add(part);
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

    public static boolean isWithin(String path, String directory) {
        return directory.equals("/") || path.equals(directory) || path.startsWith(directory + "/");
    }

    /** Removes control characters and formatting codes, keeping line breaks. */
    public static String clean(String text) {
        StringBuilder result = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\t') {
                result.append("    ");
            } else if (c == '\n' || c >= ' ' && c != 127 && c != '§') {
                result.append(c);
            }
        }
        return result.toString();
    }

    public boolean exists(String path) {
        return path.equals("/") || nodes.containsKey(path);
    }

    public boolean isDirectory(String path) {
        return path.equals("/") || nodes.containsKey(path) && nodes.get(path) == null;
    }

    public boolean isFile(String path) {
        return nodes.get(path) != null;
    }

    public String read(String path) throws FsException {
        if (!exists(path)) {
            throw new FsException("No such file or directory");
        }
        if (isDirectory(path)) {
            throw new FsException("Is a directory");
        }
        return nodes.get(path);
    }

    /** Creates or overwrites a file. */
    public void write(String path, String content, boolean append) throws FsException {
        if (isDirectory(path)) {
            throw new FsException("Is a directory");
        }
        checkParent(path);
        String old = nodes.get(path);
        String next = clean(content);
        if (append && old != null) {
            next = old + next;
        }
        if (next.length() > MAX_FILE_CHARS) {
            throw new FsException("File too large");
        }
        if (totalChars() - (old == null ? 0 : old.length()) + next.length() > MAX_TOTAL_CHARS
                || old == null && nodes.size() >= MAX_NODES) {
            throw new FsException("No space left on device");
        }
        if (old == null) {
            checkName(path);
        }
        nodes.put(path, next);
    }

    public void mkdir(String path, boolean parents) throws FsException {
        if (exists(path)) {
            if (parents && isDirectory(path)) {
                return;
            }
            throw new FsException("File exists");
        }
        if (parents) {
            mkdir(parent(path), true);
        }
        checkParent(path);
        checkName(path);
        if (nodes.size() >= MAX_NODES) {
            throw new FsException("No space left on device");
        }
        nodes.put(path, null);
    }

    /** Names of what a directory contains, sorted. */
    public List<String> list(String directory) throws FsException {
        if (!exists(directory)) {
            throw new FsException("No such file or directory");
        }
        if (!isDirectory(directory)) {
            throw new FsException("Not a directory");
        }
        return nodes.keySet().stream()
                .filter(path -> parent(path).equals(directory))
                .map(VirtualFileSystem::name)
                .sorted()
                .toList();
    }

    public void remove(String path, boolean recursive) throws FsException {
        if (path.equals("/")) {
            throw new FsException("Device or resource busy");
        }
        if (!exists(path)) {
            throw new FsException("No such file or directory");
        }
        if (isDirectory(path) && !recursive) {
            throw new FsException("Is a directory");
        }
        nodes.keySet().removeIf(node -> isWithin(node, path));
    }

    /** Copies a file, or a whole directory, onto {@code to}. Either all of it is copied or nothing. */
    public void copy(String from, String to) throws FsException {
        if (!exists(from)) {
            throw new FsException("No such file or directory");
        }
        if (isWithin(to, from)) {
            throw new FsException("Invalid argument");
        }
        if (isFile(from)) {
            write(to, nodes.get(from), false);
            return;
        }
        if (exists(to)) {
            throw new FsException("File exists");
        }
        TreeMap<String, String> before = new TreeMap<>(nodes);
        try {
            mkdir(to, false);
            for (String path : before.keySet()) {
                if (path.startsWith(from + "/")) {
                    String target = to + path.substring(from.length());
                    if (before.get(path) == null) {
                        mkdir(target, false);
                    } else {
                        write(target, before.get(path), false);
                    }
                }
            }
        } catch (FsException e) {
            nodes.clear();
            nodes.putAll(before);
            throw e;
        }
    }

    public void move(String from, String to) throws FsException {
        if (from.equals("/") || isWithin(to, from)) {
            throw new FsException("Invalid argument");
        }
        if (!exists(from)) {
            throw new FsException("No such file or directory");
        }
        if (isDirectory(to) || isFile(to) && isDirectory(from)) {
            throw new FsException("File exists");
        }
        checkParent(to);
        TreeMap<String, String> moved = new TreeMap<>();
        for (var node : nodes.entrySet()) {
            if (isWithin(node.getKey(), from)) {
                String target = to + node.getKey().substring(from.length());
                checkName(target);
                moved.put(target, node.getValue());
            }
        }
        nodes.keySet().removeIf(node -> isWithin(node, from));
        nodes.putAll(moved);
    }

    public int totalChars() {
        return nodes.values().stream().mapToInt(content -> content == null ? 0 : content.length()).sum();
    }

    public int nodeCount() {
        return nodes.size();
    }

    private void checkParent(String path) throws FsException {
        String parent = parent(path);
        if (!exists(parent)) {
            throw new FsException("No such file or directory");
        }
        if (!isDirectory(parent)) {
            throw new FsException("Not a directory");
        }
    }

    private static void checkName(String path) throws FsException {
        String name = name(path);
        if (name.length() > MAX_NAME_LENGTH || path.split("/").length - 1 > MAX_DEPTH) {
            throw new FsException("File name too long");
        }
        if (!name.matches("[A-Za-z0-9._-]+")) {
            throw new FsException("Invalid argument");
        }
    }
}
