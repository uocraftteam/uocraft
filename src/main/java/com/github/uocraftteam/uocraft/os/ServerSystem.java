package com.github.uocraftteam.uocraft.os;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** The whole system of one server: its accounts and files. */
public final class ServerSystem {
    public static final String SHARED = "/srv/compartido";

    private final FileSystem files = new FileSystem();
    private final Map<UUID, String> users = new LinkedHashMap<>();
    @Nullable
    private UUID admin;

    public FileSystem files() {
        return files;
    }

    public @Nullable UUID admin() {
        return admin;
    }

    /** Only the first one sticks: whoever placed the server, or else whoever logs in first. */
    public void claim(UUID player) {
        if (admin == null) {
            admin = player;
        }
    }

    public boolean isAdmin(String user) {
        return admin != null && user.equals(users.get(admin));
    }

    public List<String> userNames() {
        return List.copyOf(users.values());
    }

    public boolean hasUser(String name) {
        return users.containsValue(name);
    }

    public static String home(String user) {
        return "/home/" + user;
    }

    public static String mailbox(String user) {
        return "/var/mail/" + user;
    }

    /** The account of a player, made the first time they use this server. */
    public String login(UUID player, String playerName, String hostname) throws OsException {
        layout(hostname);
        String name = users.get(player);
        if (name == null) {
            if (users.size() >= OsLimits.MAX_USERS) {
                throw new OsException("Too many users");
            }
            name = freeName(playerName);
            users.put(player, name);
        }
        claim(player);
        if (files.find(FileSystem.ROOT, home(name)) == null) {
            files.ensure(home(name), true, name, 0755);
        }
        files.ensure(mailbox(name), false, name, 0600);
        StringBuilder passwd = new StringBuilder("root:x:0:0::/root:/bin/sh\n");
        int uid = 1000;
        for (String user : users.values()) {
            passwd.append(user).append(":x:").append(uid).append(':').append(uid++).append("::").append(home(user)).append(":/bin/sh\n");
        }
        files.install("/etc/passwd", passwd.toString());
        return name;
    }

    /** The standard directories. Anything root removed comes back on the next login. */
    private void layout(String hostname) {
        boolean fresh = files.find(FileSystem.ROOT, "/etc/motd") == null;
        files.ensure("/etc", true, FileSystem.ROOT, 0755);
        files.ensure("/home", true, FileSystem.ROOT, 0755);
        files.ensure("/root", true, FileSystem.ROOT, 0700);
        files.ensure("/tmp", true, FileSystem.ROOT, 01777);
        files.ensure("/var/mail", true, FileSystem.ROOT, 0755);
        files.ensure(SHARED, true, FileSystem.ROOT, 01777);
        files.install("/etc/hostname", hostname + "\n");
        if (fresh) {
            files.install("/etc/motd", "Welcome to " + hostname + "! Type 'help' for the commands.\n"
                    + "Files in " + SHARED + " are for everyone.\n");
        }
    }

    private String freeName(String playerName) {
        StringBuilder clean = new StringBuilder();
        for (char c : playerName.toLowerCase(Locale.ROOT).toCharArray()) {
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-') {
                clean.append(c);
            }
        }
        String base = clean.isEmpty() || !Character.isLetter(clean.charAt(0)) ? "u" + clean : clean.toString();
        base = base.substring(0, Math.min(base.length(), OsLimits.MAX_USERNAME - 2));
        String name = base;
        for (int i = 2; users.containsValue(name) || name.equals(FileSystem.ROOT) || name.equals("all"); i++) {
            name = base + i;
        }
        return name;
    }

    public void sendMail(String from, String to, String text, long time) throws OsException {
        if (!hasUser(to)) {
            throw new OsException("No such user");
        }
        files.deliver(mailbox(to), to, "From " + from + "  " + Shell.date(time) + "\n" + text.strip() + "\n\n");
    }

    // ---- saving ----

    public DiskData save() {
        List<DiskData.User> savedUsers = users.entrySet().stream()
                .map(e -> new DiskData.User(e.getKey().toString(), e.getValue())).toList();
        List<DiskData.Entry> entries = new ArrayList<>();
        files.walk((path, node) -> entries.add(new DiskData.Entry(path, node.isDirectory(), node.owner, node.mode,
                node.time, node.revision, node.content)));
        return new DiskData(admin == null ? "" : admin.toString(), files.revision(), savedUsers, List.copyOf(entries));
    }

    public static ServerSystem load(DiskData data) {
        ServerSystem system = new ServerSystem();
        system.admin = uuid(data.admin());
        for (DiskData.User user : data.users()) {
            UUID id = uuid(user.uuid());
            if (id != null) {
                system.users.put(id, user.name());
            }
        }
        for (DiskData.Entry e : data.entries()) {
            system.files.restore(e.path(), e.directory(), e.owner(), e.mode(), e.time(), e.revision(), e.content());
        }
        system.files.restoreRevision(data.revision());
        return system;
    }

    private static @Nullable UUID uuid(String text) {
        try {
            return text.isEmpty() ? null : UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
