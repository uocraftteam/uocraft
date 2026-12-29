package com.github.uocraftteam.uocraft.os;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.BiConsumer;

/**
 * The files of one server, kept only in memory: nothing here ever touches the real disk.
 * <p>
 * Permissions work like Unix: the owner gets the first triad of the mode, the members of the group of the file the
 * second and everyone else the last. Every user has a group of their own name. The user "root" may do anything,
 * except change what the system manages by itself in {@link #MANAGED}.
 */
public final class FileSystem {
    public static final String ROOT = "root";
    /** Where the tasks of the class live: everybody sees it as read only. */
    public static final String MANAGED = "/var/tasks";
    static final int STICKY = 01000;
    private static final int R = 4;
    private static final int W = 2;
    private static final int X = 1;

    private final Node root = new Node(true, ROOT, 0755, 0, 0);
    private long revision;
    /** Game time stamped on whatever changes. */
    private long now;

    /** Whether a user belongs to a group other than their own. */
    private BiPredicate<String, String> members = (user, group) -> false;

    void setMembers(BiPredicate<String, String> members) {
        this.members = members;
    }

    public long revision() {
        return revision;
    }

    public void setTime(long time) {
        this.now = time;
    }

    // ---- paths ----

    /** The absolute, normalised form of {@code path} as seen from {@code cwd}. "~" is already expanded. */
    public static String absolute(String cwd, String path) {
        List<String> parts = new ArrayList<>();
        String full = path.startsWith("/") ? path : cwd + "/" + path;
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

    public static String parentOf(String path) {
        int slash = path.lastIndexOf('/');
        return slash <= 0 ? "/" : path.substring(0, slash);
    }

    public static String nameOf(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    public static String join(String directory, String name) {
        return directory.equals("/") ? "/" + name : directory + "/" + name;
    }

    private boolean allowed(String user, Node node, int bits) {
        if (user.equals(ROOT)) {
            return true;
        }
        int granted = user.equals(node.owner) ? node.mode >> 6
                : user.equals(node.group) || members.test(user, node.group) ? node.mode >> 3 : node.mode;
        return (granted & bits) == bits;
    }

    /** Finds a node, needing search permission on every directory above it. */
    public Node get(String user, String path) throws OsException {
        Node node = root;
        for (String part : path.split("/")) {
            if (part.isEmpty()) {
                continue;
            }
            if (node.children == null) {
                throw new OsException("Not a directory");
            }
            if (!allowed(user, node, X)) {
                throw new OsException("Permission denied");
            }
            node = node.children.get(part);
            if (node == null) {
                throw new OsException("No such file or directory");
            }
        }
        return node;
    }

    public @Nullable Node find(String user, String path) {
        try {
            return get(user, path);
        } catch (OsException e) {
            return null;
        }
    }

    public boolean can(String user, Node node, char what) {
        return allowed(user, node, what == 'r' ? R : what == 'w' ? W : X);
    }

    /** Names and nodes inside a directory, sorted by name. */
    public Map<String, Node> list(String user, String path) throws OsException {
        Node node = get(user, path);
        if (node.children == null) {
            throw new OsException("Not a directory");
        }
        if (!allowed(user, node, R)) {
            throw new OsException("Permission denied");
        }
        return node.children;
    }

    public String read(String user, String path) throws OsException {
        Node node = get(user, path);
        if (node.children != null) {
            throw new OsException("Is a directory");
        }
        if (!allowed(user, node, R)) {
            throw new OsException("Permission denied");
        }
        return node.content;
    }

    // ---- changes ----

    public void write(String user, String path, String content, boolean append) throws OsException {
        checkManaged(path);
        Node node = find(user, path);
        if (node == null) {
            checkContent(content.length(), content.length());
            create(user, path, false, 0644).content = content;
            return;
        }
        if (node.children != null) {
            throw new OsException("Is a directory");
        }
        if (!allowed(user, node, W)) {
            throw new OsException("Permission denied");
        }
        String result = append ? node.content + content : content;
        checkContent(result.length(), result.length() - node.content.length());
        node.content = result;
        touched(node);
    }

    private void checkContent(int fileLength, int growth) throws OsException {
        if (fileLength > OsLimits.MAX_FILE_CHARS) {
            throw new OsException("File too large");
        }
        if (growth > 0 && usedChars() + growth > OsLimits.MAX_TOTAL_CHARS) {
            throw new OsException("No space left on device");
        }
    }

    public void mkdir(String user, String path) throws OsException {
        create(user, path, true, 0755);
    }

    /** Creates an empty file, or just updates the time of an existing one. */
    public void touch(String user, String path) throws OsException {
        checkManaged(path);
        Node node = find(user, path);
        if (node == null) {
            create(user, path, false, 0644);
        } else if (allowed(user, node, W)) {
            node.time = now;
            revision++;
        } else {
            throw new OsException("Permission denied");
        }
    }

    private static void checkManaged(String path) throws OsException {
        if (inside(path, MANAGED)) {
            throw new OsException("Read-only file system");
        }
    }

    private Node create(String user, String path, boolean directory, int mode) throws OsException {
        checkManaged(path);
        if (path.equals("/")) {
            throw new OsException("File exists");
        }
        Node parent = get(user, parentOf(path));
        String name = nameOf(path);
        if (parent.children == null) {
            throw new OsException("Not a directory");
        }
        if (parent.children.containsKey(name)) {
            throw new OsException("File exists");
        }
        if (!allowed(user, parent, W | X)) {
            throw new OsException("Permission denied");
        }
        checkName(path);
        if (count() >= OsLimits.MAX_NODES) {
            throw new OsException("No space left on device");
        }
        return add(parent, name, directory, user, mode);
    }

    private static void checkName(String path) throws OsException {
        String name = nameOf(path);
        if (name.length() > OsLimits.MAX_NAME || path.length() > OsLimits.MAX_PATH) {
            throw new OsException("File name too long");
        }
        if (path.chars().filter(c -> c == '/').count() > OsLimits.MAX_DEPTH) {
            throw new OsException("Too many levels of directories");
        }
        if (name.chars().anyMatch(c -> c < 32 || c == 127 || c == '§')) {
            throw new OsException("Invalid argument");
        }
    }

    private Node add(Node parent, String name, boolean directory, String owner, int mode) {
        Node node = new Node(directory, owner, mode, now, ++revision);
        parent.children.put(name, node);
        parent.time = now;
        parent.revision = revision;
        return node;
    }

    private void touched(Node node) {
        node.time = now;
        node.revision = ++revision;
    }

    /** Whether {@code user} may take {@code name} out of {@code parent}. */
    private void checkUnlink(String user, Node parent, Node child) throws OsException {
        if (!allowed(user, parent, W | X)) {
            throw new OsException("Permission denied");
        }
        if ((parent.mode & STICKY) != 0 && !user.equals(ROOT) && !user.equals(child.owner) && !user.equals(parent.owner)) {
            throw new OsException("Operation not permitted");
        }
    }

    /** Everything below a directory must be removable before any of it goes. */
    private void checkTree(String user, Node directory) throws OsException {
        for (Node child : directory.children.values()) {
            checkUnlink(user, directory, child);
            if (child.children != null) {
                if (!child.children.isEmpty() && !allowed(user, child, R)) {
                    throw new OsException("Permission denied");
                }
                checkTree(user, child);
            }
        }
    }

    public void remove(String user, String path, boolean recursive) throws OsException {
        if (path.equals("/")) {
            throw new OsException("Permission denied");
        }
        if (inside(path, MANAGED) || inside(MANAGED, path)) {
            throw new OsException("Read-only file system");
        }
        Node node = get(user, path);
        Node parent = get(user, parentOf(path));
        if (node.children != null && !recursive) {
            throw new OsException("Is a directory");
        }
        checkUnlink(user, parent, node);
        if (node.children != null) {
            checkTree(user, node);
        }
        parent.children.remove(nameOf(path));
        touched(parent);
    }

    private static boolean inside(String path, String directory) {
        return path.equals(directory) || path.startsWith(directory.equals("/") ? "/" : directory + "/");
    }

    public void move(String user, String from, String to) throws OsException {
        Node node = get(user, from);
        if (from.equals("/")) {
            throw new OsException("Permission denied");
        }
        if (from.equals(to)) {
            throw new OsException("Source and destination are the same file");
        }
        if (inside(to, from)) {
            throw new OsException("Cannot move a directory into itself");
        }
        if (inside(MANAGED, from) || inside(from, MANAGED) || inside(to, MANAGED)) {
            throw new OsException("Read-only file system");
        }
        Node source = get(user, parentOf(from));
        Node target = get(user, parentOf(to));
        if (target.children == null) {
            throw new OsException("Not a directory");
        }
        checkUnlink(user, source, node);
        Node replaced = target.children.get(nameOf(to));
        if (replaced != null) {
            if (replaced.children != null || node.children != null) {
                throw new OsException("File exists");
            }
            checkUnlink(user, target, replaced);
        } else if (!allowed(user, target, W | X)) {
            throw new OsException("Permission denied");
        }
        checkName(to);
        if (to.length() + depthBelow(node) > OsLimits.MAX_PATH
                || to.chars().filter(c -> c == '/').count() + levels(node) > OsLimits.MAX_DEPTH) {
            throw new OsException("File name too long");
        }
        source.children.remove(nameOf(from));
        target.children.put(nameOf(to), node);
        touched(source);
        touched(target);
        touched(node);
    }

    private static int depthBelow(Node node) {
        return node.children == null ? 0 : node.children.entrySet().stream()
                .mapToInt(e -> 1 + e.getKey().length() + depthBelow(e.getValue())).max().orElse(0);
    }

    private static int levels(Node node) {
        return node.children == null ? 0 : node.children.values().stream().mapToInt(c -> 1 + levels(c)).max().orElse(0);
    }

    public void copy(String user, String from, String to, boolean recursive) throws OsException {
        Node node = get(user, from);
        if (node.children != null && !recursive) {
            throw new OsException("Omitting directory");
        }
        if (from.equals(to)) {
            throw new OsException("Source and destination are the same file");
        }
        if (node.children != null && inside(to, from)) {
            throw new OsException("Cannot copy a directory into itself");
        }
        if (node.children == null) {
            write(user, to, read(user, from), false);
            return;
        }
        if (!allowed(user, node, R | X)) {
            throw new OsException("Permission denied");
        }
        Node existing = find(user, to);
        if (existing == null) {
            mkdir(user, to);
        } else if (existing.children == null) {
            throw new OsException("Not a directory");
        }
        for (String name : List.copyOf(node.children.keySet())) {
            copy(user, join(from, name), join(to, name), true);
        }
    }

    public void chmod(String user, String path, int mode) throws OsException {
        checkManaged(path);
        Node node = get(user, path);
        if (!user.equals(ROOT) && !user.equals(node.owner)) {
            throw new OsException("Operation not permitted");
        }
        node.mode = mode & 01777;
        touched(node);
    }

    public void chown(String user, String path, String owner) throws OsException {
        checkManaged(path);
        Node node = get(user, path);
        if (!user.equals(ROOT)) {
            throw new OsException("Operation not permitted");
        }
        node.owner = owner;
        touched(node);
    }

    /** As in Unix, the owner may only hand the file to a group they belong to. */
    public void chgrp(String user, String path, String group) throws OsException {
        checkManaged(path);
        Node node = get(user, path);
        if (!user.equals(ROOT)
                && !(user.equals(node.owner) && (user.equals(group) || members.test(user, group)))) {
            throw new OsException("Operation not permitted");
        }
        node.group = group;
        touched(node);
    }

    // ---- system use, without permission checks ----

    /** Creates the file or directory if it is missing, ignoring permissions and the node limit. */
    Node ensure(String path, boolean directory, String owner, int mode) {
        if (path.equals("/")) {
            return root;
        }
        Node parent = ensure(parentOf(path), true, ROOT, 0755);
        Node node = parent.children == null ? null : parent.children.get(nameOf(path));
        if (node == null || node.isDirectory() != directory) {
            node = add(parent, nameOf(path), directory, owner, mode);
        }
        return node;
    }

    /** Replaces the content of a system file, only if it changes. */
    void install(String path, String content) {
        Node node = ensure(path, false, ROOT, 0644);
        if (!node.content.equals(content)) {
            node.content = content;
            touched(node);
        }
    }

    /** Writes a file the system manages, whatever its permissions say. */
    void put(String path, String group, int mode, String content) {
        Node node = ensure(path, false, ROOT, mode);
        node.group = group;
        node.content = content;
        touched(node);
    }

    /** A directory the system manages. */
    void putDirectory(String path, String group, int mode) {
        Node node = ensure(path, true, ROOT, mode);
        if (!node.group.equals(group) || node.mode != mode) {
            node.group = group;
            node.mode = mode;
            touched(node);
        }
    }

    void delete(String path) {
        Node parent = find(ROOT, parentOf(path));
        if (parent != null && parent.children != null && parent.children.remove(nameOf(path)) != null) {
            touched(parent);
        }
    }

    /** Delivers to a mailbox, which the sender cannot write by themselves. */
    void deliver(String path, String owner, String text) throws OsException {
        Node node = ensure(path, false, owner, 0600);
        if (node.content.length() + text.length() > OsLimits.MAX_FILE_CHARS
                || usedChars() + text.length() > OsLimits.MAX_TOTAL_CHARS) {
            throw new OsException("Mailbox full");
        }
        node.content += text;
        touched(node);
    }

    // ---- totals and saving ----

    /** Files and directories of the users; what the system manages has its own limits. */
    public int count() {
        int[] count = {0};
        walk((path, node) -> count[0] += inside(path, MANAGED) ? 0 : 1);
        return count[0];
    }

    public int usedChars() {
        int[] used = {0};
        walk((path, node) -> used[0] += inside(path, MANAGED) ? 0 : node.content.length());
        return used[0];
    }

    int managedChars() {
        int[] used = {0};
        walk((path, node) -> used[0] += inside(path, MANAGED) ? node.content.length() : 0);
        return used[0];
    }

    /** Visits every node but "/", parents before their children. */
    void walk(BiConsumer<String, Node> visitor) {
        walk("/", root, visitor);
    }

    private static void walk(String path, Node directory, BiConsumer<String, Node> visitor) {
        directory.children.forEach((name, node) -> {
            String child = join(path, name);
            visitor.accept(child, node);
            if (node.children != null) {
                walk(child, node, visitor);
            }
        });
    }

    /** Puts back a saved node; its parent was restored before. */
    void restore(String path, boolean directory, String owner, String group, int mode, long time, long nodeRevision,
                 String content) {
        Node parent = find(ROOT, parentOf(path));
        if (parent == null || parent.children == null || nameOf(path).isEmpty()) {
            return;
        }
        Node node = new Node(directory, owner, mode, time, nodeRevision);
        node.content = content;
        node.group = group.isEmpty() ? owner : group;
        parent.children.put(nameOf(path), node);
        revision = Math.max(revision, nodeRevision);
    }

    void restoreRevision(long saved) {
        revision = Math.max(revision, saved);
    }
}
