package com.github.uocraftteam.uocraft.os;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The whole system of one server: its accounts and files. */
public final class ServerSystem {
    public static final String SHARED = "/srv/compartido";
    public static final String TEACHERS = "profesores";
    public static final String STUDENTS = "alumnos";
    /** The only groups with members; besides them each user has a group of their own name. */
    public static final List<String> GROUPS = List.of(TEACHERS, STUDENTS);

    private final FileSystem files = new FileSystem();
    private final Map<UUID, String> users = new LinkedHashMap<>();
    private final Set<DiskData.Member> members = new LinkedHashSet<>();
    @Nullable
    private UUID admin;

    public ServerSystem() {
        files.setMembers(this::inGroup);
    }

    public boolean inGroup(String user, String group) {
        return members.contains(new DiskData.Member(user, group));
    }

    public void setMember(String user, String group, boolean member) {
        DiskData.Member entry = new DiskData.Member(user, group);
        if (member ? members.add(entry) : members.remove(entry)) {
            writeGroups();
        }
    }

    /** The groups of a user, their own first. */
    public List<String> groupsOf(String user) {
        List<String> groups = new ArrayList<>();
        groups.add(user);
        GROUPS.stream().filter(group -> inGroup(user, group)).forEach(groups::add);
        return groups;
    }

    /** Also how a change of membership reaches the open windows: it is a change of a file. */
    private void writeGroups() {
        StringBuilder text = new StringBuilder();
        for (String group : GROUPS) {
            text.append(group).append(":x:").append(String.join(",",
                    users.values().stream().filter(user -> inGroup(user, group)).toList())).append('\n');
        }
        files.install("/etc/group", text.toString());
    }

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
        boolean newAccount = name == null;
        if (newAccount) {
            if (users.size() >= OsLimits.MAX_USERS) {
                throw new OsException("Too many users");
            }
            name = freeName(playerName);
            users.put(player, name);
        }
        claim(player);
        if (newAccount) {
            // The administrator starts as the teacher and everyone else as a student
            members.add(new DiskData.Member(name, player.equals(admin) ? TEACHERS : STUDENTS));
        }
        writeGroups();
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
        files.putDirectory(FileSystem.MANAGED, TEACHERS, 0755);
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
        for (int i = 2; users.containsValue(name) || name.equals(FileSystem.ROOT) || name.equals("all")
                || GROUPS.contains(name); i++) {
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
                node.time, node.revision, node.content, node.group)));
        return new DiskData(admin == null ? "" : admin.toString(), files.revision(), savedUsers, List.copyOf(entries),
                Optional.of(List.copyOf(members)));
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
            system.files.restore(e.path(), e.directory(), e.owner(), e.group(), e.mode(), e.time(), e.revision(),
                    e.content());
        }
        system.files.restoreRevision(data.revision());
        if (data.groups().isPresent()) {
            system.members.addAll(data.groups().get());
        } else {
            // Saved before there were groups: hand them out as for new accounts
            system.users.forEach((id, name) -> system.members.add(
                    new DiskData.Member(name, id.equals(system.admin) ? TEACHERS : STUDENTS)));
        }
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
