package com.github.uocraftteam.uocraft.os;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The tasks of the class. It works like a program that runs as root: it is the only thing that writes
 * {@link FileSystem#MANAGED}, and it checks who asks. Everyone can read the statements; submissions and grades
 * can only be read by the teachers, and a student only learns their own grade through it.
 * <pre>
 * /var/tasks/ID/task          title, last day, author and statement
 * /var/tasks/ID/entregas/USER the copy a student handed in
 * /var/tasks/ID/notas/USER    grade and comment
 * </pre>
 */
public final class Classroom {
    /** {@code deadline} is the last day of the world to hand in, or 0 without one. */
    public record Task(int id, String title, long deadline, String author, String statement) {
        public boolean closed(long time) {
            return deadline > 0 && day(time) > deadline;
        }
    }

    /** What one student did in a task; grade and comment are empty until graded. */
    public record Work(String student, boolean submitted, String grade, String comment) {
    }

    private Classroom() {
    }

    public static long day(long time) {
        return (time + 6000) / 24000 + 1;
    }

    public static boolean teaches(ServerSystem system, String user) {
        return user.equals(FileSystem.ROOT) || system.inGroup(user, ServerSystem.TEACHERS);
    }

    private static String directory(int id) {
        return FileSystem.MANAGED + "/" + id;
    }

    public static String submission(int id, String student) {
        return directory(id) + "/entregas/" + student;
    }

    private static String gradeFile(int id, String student) {
        return directory(id) + "/notas/" + student;
    }

    private static String content(ServerSystem system, String path) {
        Node node = system.files().find(FileSystem.ROOT, path);
        return node == null || node.isDirectory() ? "" : node.content;
    }

    public static List<Task> tasks(ServerSystem system) {
        List<Task> tasks = new ArrayList<>();
        Node all = system.files().find(FileSystem.ROOT, FileSystem.MANAGED);
        if (all == null || !all.isDirectory()) {
            return tasks;
        }
        for (Map.Entry<String, Node> entry : all.children.entrySet()) {
            Task task = parse(entry.getKey(), content(system, FileSystem.MANAGED + "/" + entry.getKey() + "/task"));
            if (task != null) {
                tasks.add(task);
            }
        }
        tasks.sort(Comparator.comparingInt(Task::id));
        return tasks;
    }

    private static @Nullable Task parse(String id, String text) {
        String[] lines = text.split("\n", 4);
        if (lines.length < 4) {
            return null;
        }
        try {
            return new Task(Integer.parseInt(id), lines[0], Long.parseLong(lines[1]), lines[2], lines[3].stripTrailing());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Task task(ServerSystem system, int id) throws OsException {
        return tasks(system).stream().filter(task -> task.id() == id).findFirst()
                .orElseThrow(() -> new OsException("No such task"));
    }

    public static Work work(ServerSystem system, int id, String student) {
        boolean submitted = system.files().find(FileSystem.ROOT, submission(id, student)) != null;
        String[] grade = content(system, gradeFile(id, student)).split("\n", 2);
        return new Work(student, submitted, grade[0], grade.length > 1 ? grade[1].stripTrailing() : "");
    }

    /** Every student, plus whoever handed something in and is no longer one. */
    public static List<Work> works(ServerSystem system, int id) {
        return system.userNames().stream().map(user -> work(system, id, user))
                .filter(work -> work.submitted() || system.inGroup(work.student(), ServerSystem.STUDENTS))
                .toList();
    }

    private static void teacher(ServerSystem system, String user) throws OsException {
        if (!teaches(system, user)) {
            throw new OsException("Permission denied: only for " + ServerSystem.TEACHERS);
        }
    }

    private static void quota(ServerSystem system, int growth) throws OsException {
        if (growth > 0 && system.files().managedChars() + growth > OsLimits.MAX_TASK_CHARS) {
            throw new OsException("No space left for tasks");
        }
    }

    public static int create(ServerSystem system, String user, String title, long deadline, String statement, long time)
            throws OsException {
        teacher(system, user);
        title = title.replace('\n', ' ').replace('\t', ' ').strip();
        if (title.isEmpty() || title.length() > OsLimits.MAX_TASK_TITLE) {
            throw new OsException("The title must have 1 to " + OsLimits.MAX_TASK_TITLE + " characters");
        }
        if (statement.length() > OsLimits.MAX_STATEMENT) {
            throw new OsException("Statement too long");
        }
        if (deadline != 0 && deadline < day(time)) {
            throw new OsException("That day is already past");
        }
        List<Task> tasks = tasks(system);
        if (tasks.size() >= OsLimits.MAX_TASKS) {
            throw new OsException("Too many tasks");
        }
        int id = tasks.isEmpty() ? 1 : tasks.getLast().id() + 1;
        String text = title + "\n" + deadline + "\n" + user + "\n" + statement.strip() + "\n";
        quota(system, text.length());
        FileSystem files = system.files();
        files.putDirectory(directory(id), ServerSystem.TEACHERS, 0755);
        files.put(directory(id) + "/task", ServerSystem.TEACHERS, 0644, text);
        files.putDirectory(directory(id) + "/entregas", ServerSystem.TEACHERS, 0750);
        files.putDirectory(directory(id) + "/notas", ServerSystem.TEACHERS, 0750);
        return id;
    }

    public static void remove(ServerSystem system, String user, int id) throws OsException {
        teacher(system, user);
        task(system, id);
        system.files().delete(directory(id));
    }

    /** Keeps a copy of {@code text}; handing in again replaces it until the last day or until it is graded. */
    public static void submit(ServerSystem system, String user, int id, String text, long time) throws OsException {
        Task task = task(system, id);
        if (!system.inGroup(user, ServerSystem.STUDENTS)) {
            throw new OsException("Permission denied: only for " + ServerSystem.STUDENTS);
        }
        if (task.closed(time)) {
            throw new OsException("The deadline was day " + task.deadline());
        }
        if (!work(system, id, user).grade().isEmpty()) {
            throw new OsException("Already graded");
        }
        quota(system, text.length() - content(system, submission(id, user)).length());
        system.files().put(submission(id, user), ServerSystem.TEACHERS, 0640, text);
    }

    /** A grade from 0 to 10 with at most one decimal, or null if it is not one. */
    public static @Nullable String parseGrade(String text) {
        String value = text.strip().replace(',', '.');
        int dot = value.indexOf('.');
        String whole = dot < 0 ? value : value.substring(0, dot);
        String decimal = dot < 0 ? "0" : value.substring(dot + 1);
        if (whole.isEmpty() || whole.length() > 2 || decimal.length() != 1
                || !(whole + decimal).chars().allMatch(c -> c >= '0' && c <= '9')) {
            return null;
        }
        int tenths = Integer.parseInt(whole) * 10 + Integer.parseInt(decimal);
        return tenths > 100 ? null : tenths % 10 == 0 ? String.valueOf(tenths / 10) : tenths / 10 + "." + tenths % 10;
    }

    /**
     * Stores the grade and mails it to the student. Returns false if it was stored but the mail did not fit in
     * their mailbox.
     */
    public static boolean grade(ServerSystem system, String user, int id, String student, String grade, String comment,
                                long time) throws OsException {
        teacher(system, user);
        Task task = task(system, id);
        if (student.equals(user)) {
            throw new OsException("You cannot grade yourself");
        }
        if (!system.hasUser(student) || !work(system, id, student).submitted()) {
            throw new OsException(student + " has not handed in that task");
        }
        String value = parseGrade(grade);
        if (value == null) {
            throw new OsException("The grade goes from 0 to 10, with one decimal at most");
        }
        comment = comment.replace('\n', ' ').replace('\t', ' ').strip();
        if (comment.length() > OsLimits.MAX_COMMENT) {
            comment = comment.substring(0, OsLimits.MAX_COMMENT);
        }
        String text = value + "\n" + comment + "\n";
        quota(system, text.length() - content(system, gradeFile(id, student)).length());
        system.files().put(gradeFile(id, student), ServerSystem.TEACHERS, 0640, text);
        try {
            system.sendMail(user, student, "Task " + id + " \"" + task.title() + "\": " + value + "/10"
                    + (comment.isEmpty() ? "" : "\n" + comment), time);
            return true;
        } catch (OsException e) {
            return false;
        }
    }
}
