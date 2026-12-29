package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.os.Classroom;
import com.github.uocraftteam.uocraft.os.FileSystem;
import com.github.uocraftteam.uocraft.os.OsLimits;
import com.github.uocraftteam.uocraft.os.OsRequestPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** The tasks of the class: teachers set and grade them, students hand files in. */
final class TasksWindow extends OsWindow {
    private enum View { LIST, DETAIL, NEW }

    private record Row(int id, String title, long deadline, boolean closed, String state) {
    }

    private record Work(String student, boolean submitted, String grade, String comment) {
    }

    private View view = View.LIST;
    private boolean teacher;
    private long day;
    private List<Row> tasks = List.of();
    private String message = "";
    private int first;
    /** The task on screen. */
    private int id;
    private String name = "";
    private String author = "";
    private long deadline;
    private boolean closed;
    private final List<String> statement = new ArrayList<>();
    private final List<Work> works = new ArrayList<>();
    private String chosen = "";
    private boolean confirming;

    private final TextBuffer file = new TextBuffer(OsLimits.MAX_PATH, false);
    private final TextBuffer grade = new TextBuffer(4, false);
    private final TextBuffer comment = new TextBuffer(OsLimits.MAX_COMMENT, false);
    private final TextBuffer newTitle = new TextBuffer(OsLimits.MAX_TASK_TITLE, false);
    private final TextBuffer newDay = new TextBuffer(5, false);
    private final TextBuffer newText = new TextBuffer(OsLimits.MAX_STATEMENT, true);
    private TextBuffer typing = file;
    private boolean selecting;
    private int textTop;

    TasksWindow(OsScreen os) {
        super(os, "tasks", 80, 14, 280, 200, 230, 170);
        newText.wrap = true;
    }

    @Override
    void reset() {
        view = View.LIST;
        tasks = List.of();
        message = "";
        file.set("");
        newTitle.set("");
        newDay.set("");
        newText.set("");
        if (open) {
            opened();
        }
    }

    @Override
    void opened() {
        os.send(OsRequestPayload.TASKS, "", "", 0);
        if (view == View.DETAIL) {
            os.send(OsRequestPayload.TASK, "", "", id);
        }
    }

    @Override
    void changed() {
        opened();
    }

    void listed(String data) {
        List<String> lines = data.lines().toList();
        if (lines.isEmpty()) {
            return;
        }
        String[] head = lines.getFirst().split("\t", -1);
        teacher = head[0].equals("teacher");
        day = Long.parseLong(head[1]);
        tasks = lines.stream().skip(1).map(line -> line.split("\t", -1))
                .map(f -> new Row(Integer.parseInt(f[0]), f[1], Long.parseLong(f[2]), f[3].equals("1"), f[4])).toList();
        // The one on screen may have been removed
        if (view == View.DETAIL && tasks.stream().noneMatch(task -> task.id() == id)) {
            view = View.LIST;
        }
    }

    void detail(long task, String data) {
        if (task != id) {
            return;
        }
        statement.clear();
        works.clear();
        data.lines().forEach(line -> {
            String[] f = line.split("\t", -1);
            switch (f[0]) {
                case "title" -> name = f[1];
                case "author" -> author = f[1];
                case "deadline" -> deadline = Long.parseLong(f[1]);
                case "closed" -> closed = f[1].equals("1");
                case "role" -> teacher = f[1].equals("teacher");
                case "text" -> statement.add(f.length > 1 ? f[1] : "");
                case "work" -> works.add(new Work(f[1], f[2].equals("1"), f[3], f[4]));
                default -> {
                }
            }
        });
    }

    void result(String error) {
        message = error;
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("os.uocraft.tasks." + key, args);
    }

    private void show(int task) {
        id = task;
        view = View.DETAIL;
        name = "";
        statement.clear();
        works.clear();
        chosen = "";
        message = "";
        confirming = false;
        first = 0;
        grade.set("");
        comment.set("");
        file.set("");
        typing = file;
        os.send(OsRequestPayload.TASK, "", "", id);
    }

    private void back() {
        view = View.LIST;
        message = "";
        first = 0;
        os.send(OsRequestPayload.TASKS, "", "", 0);
    }

    private void compose() {
        view = View.NEW;
        message = "";
        typing = newTitle;
    }

    private void create() {
        String wanted = newDay.get().strip();
        long last = 0;
        if (!wanted.isEmpty()) {
            if (!wanted.chars().allMatch(c -> c >= '0' && c <= '9')) {
                message = label("bad_day").getString();
                return;
            }
            last = Long.parseLong(wanted);
        }
        if (newTitle.get().isBlank()) {
            message = label("need_title").getString();
            return;
        }
        os.send(OsRequestPayload.TASK_ADD, newTitle.get().strip(), newText.get(), last);
        newTitle.set("");
        newDay.set("");
        newText.set("");
        back();
    }

    private void submit() {
        String typed = file.get().strip();
        if (!typed.isEmpty()) {
            String full = typed.equals("~") || typed.startsWith("~/") ? os.home + typed.substring(1) : typed;
            message = "";
            os.send(OsRequestPayload.TASK_SUBMIT, FileSystem.absolute(os.home, full), "", id);
        }
    }

    private void grade() {
        if (Classroom.parseGrade(grade.get()) == null) {
            message = label("bad_grade").getString();
            return;
        }
        message = "";
        os.send(OsRequestPayload.TASK_GRADE, chosen, grade.get().strip() + "\n" + comment.get(), id);
    }

    private void choose(Work work) {
        chosen = work.student();
        grade.set(work.grade());
        comment.set(work.comment());
        typing = grade;
        message = "";
    }

    @Override
    void content(int x, int y, int w, int h, boolean focused) {
        selecting = false;
        switch (view) {
            case LIST -> list(x, y, w, h);
            case DETAIL -> detail(x, y, w, h, focused);
            case NEW -> create(x, y, w, h, focused);
        }
        fit(message, x + 4, y + h - 10, w - 8, Draw.ERROR);
    }

    private String when(long last) {
        return last == 0 ? "" : label("until", last).getString();
    }

    private String state(Row task) {
        if (teacher) {
            return label("handed_count", task.state()).getString();
        }
        return task.state().isEmpty() ? label(task.closed() ? "missed" : "pending").getString()
                : task.state().equals("in") ? label("handed").getString() : label("grade_is", task.state()).getString();
    }

    private void list(int x, int y, int w, int h) {
        Draw.text(g, font, label("today", day).getString(), x + 5, y + 5, Draw.DIM);
        if (teacher) {
            button(x + w - 3 - buttonWidth(label("new")), y + 3, label("new"), this::compose);
        }
        int top = y + 18;
        int bottom = y + h - 13;
        g.fill(x + 2, top, x + w - 2, bottom, Draw.DEEP);
        int visible = Math.max(1, (bottom - top) / 23);
        first = Math.max(0, Math.min(first, tasks.size() - visible));
        for (int i = first; i < Math.min(tasks.size(), first + visible); i++) {
            Row task = tasks.get(i);
            int row = top + (i - first) * 23;
            if (area(x + 2, row, w - 6, 22, () -> show(task.id()))) {
                g.fill(x + 2, row, x + w - 6, row + 22, Draw.RAISED);
            }
            fit(task.id() + ". " + task.title(), x + 6, row + 2, w - 14, Draw.INK);
            String state = state(task);
            int stateWidth = font.width(state);
            boolean done = !teacher && !task.state().isEmpty();
            Draw.text(g, font, state, x + w - 8 - stateWidth, row + 12, done ? Draw.ACCENT : Draw.WARNING);
            fit(when(task.deadline()), x + 6, row + 12, w - 20 - stateWidth, Draw.DIM);
        }
        if (tasks.isEmpty()) {
            Draw.text(g, font, label("none").getString(), x + 6, top + 4, Draw.DIM);
        }
        Draw.scrollbar(g, x + w - 5, top, bottom - top, tasks.size(), visible, first);
    }

    private void detail(int x, int y, int w, int h, boolean focused) {
        flow(x + 3, y + 3, x + w - 3);
        flowButton(label("back"), this::back);
        if (teacher) {
            flowButton(label(confirming ? "confirm" : "delete"), () -> {
                if (confirming) {
                    os.send(OsRequestPayload.TASK_REMOVE, "", "", id);
                }
                confirming = !confirming;
            });
        }
        fit(name, x + 5, y + 18, w - 10, Draw.ACCENT);
        String by = label("by", author).getString() + (deadline == 0 ? "" : " - " + when(deadline))
                + (closed ? " (" + label("closed").getString() + ")" : "");
        fit(by, x + 5, y + 29, w - 10, Draw.DIM);

        // What is at the bottom depends on who looks; the statement takes what is left
        int controls = teacher ? (chosen.isEmpty() ? 0 : 46) : 30;
        int bottom = y + h - 13 - controls;
        int top = y + 40;
        List<FormattedCharSequence> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        List<Work> rows = new ArrayList<>();
        for (String line : statement) {
            for (FormattedCharSequence part : line.isEmpty() ? List.of(FormattedCharSequence.EMPTY)
                    : font.split(Component.literal(line), w - 14)) {
                lines.add(part);
                colors.add(Draw.INK);
                rows.add(null);
            }
        }
        if (teacher) {
            lines.add(label("submissions").getVisualOrderText());
            colors.add(Draw.DIM);
            rows.add(null);
            for (Work work : works) {
                lines.add(FormattedCharSequence.EMPTY);
                colors.add(Draw.INK);
                rows.add(work);
            }
        }
        g.fill(x + 2, top, x + w - 2, bottom, Draw.DEEP);
        int visible = Math.max(1, (bottom - top - 2) / 13);
        first = Math.max(0, Math.min(first, lines.size() - visible));
        for (int i = first; i < Math.min(lines.size(), first + visible); i++) {
            int row = top + 2 + (i - first) * 13;
            Work work = rows.get(i);
            if (work == null) {
                g.text(font, lines.get(i), x + 6, row + 1, colors.get(i), false);
                continue;
            }
            boolean over = work.submitted() && area(x + 2, row - 1, w - 6, 13, () -> choose(work));
            if (work.student().equals(chosen)) {
                g.fill(x + 2, row - 1, x + w - 6, row + 12, Draw.ACCENT_DARK);
            } else if (over) {
                g.fill(x + 2, row - 1, x + w - 6, row + 12, Draw.RAISED);
            }
            String state = !work.submitted() ? label("nothing").getString()
                    : work.grade().isEmpty() ? label("handed").getString() : label("grade_is", work.grade()).getString();
            Draw.text(g, font, state, x + w - 10 - font.width(state), row + 1,
                    work.submitted() ? Draw.INK : Draw.DIM);
            fit(work.student(), x + 8, row + 1, w - 24 - font.width(state), work.submitted() ? Draw.INK : Draw.DIM);
        }
        Draw.scrollbar(g, x + w - 5, top, bottom - top, lines.size(), visible, first);

        if (teacher && !chosen.isEmpty()) {
            Component mark = label("grade");
            int at = x + 7 + font.width(mark);
            Draw.text(g, font, mark.getString(), x + 4, bottom + 6, Draw.DIM);
            field(at, bottom + 3, 34, grade, focused && typing == grade, () -> typing = grade);
            at += 38;
            at += button(at, bottom + 3, label("set_grade"), this::grade) + 3;
            button(at, bottom + 3, label("open"), () -> os.edit(Classroom.submission(id, chosen)));
            Component note = label("comment");
            int noteAt = x + 7 + font.width(note);
            Draw.text(g, font, note.getString(), x + 4, bottom + 21, Draw.DIM);
            field(noteAt, bottom + 18, x + w - 4 - noteAt, comment, focused && typing == comment, () -> typing = comment);
        } else if (!teacher && !works.isEmpty()) {
            Work mine = works.getFirst();
            String state = !mine.grade().isEmpty()
                    ? label("grade_is", mine.grade()).getString() + (mine.comment().isEmpty() ? "" : " - " + mine.comment())
                    : mine.submitted() ? label("handed").getString() : label(closed ? "missed" : "pending").getString();
            fit(state, x + 5, bottom + 4, w - 10, Draw.WARNING);
            if (mine.grade().isEmpty() && !closed) {
                Component ask = label("file");
                int at = x + 7 + font.width(ask);
                int send = buttonWidth(label(mine.submitted() ? "again" : "submit"));
                Draw.text(g, font, ask.getString(), x + 4, bottom + 18, Draw.DIM);
                field(at, bottom + 15, x + w - 6 - send - at, file, focused && typing == file, () -> typing = file);
                button(x + w - 3 - send, bottom + 15, label(mine.submitted() ? "again" : "submit"), this::submit);
            }
        }
    }

    private void create(int x, int y, int w, int h, boolean focused) {
        Component titleLabel = label("title");
        Component dayLabel = label("last_day");
        int at = x + 7 + Math.max(font.width(titleLabel), font.width(dayLabel));
        Draw.text(g, font, titleLabel.getString(), x + 4, y + 7, Draw.DIM);
        field(at, y + 4, x + w - 4 - at, newTitle, focused && typing == newTitle, () -> typing = newTitle);
        Draw.text(g, font, dayLabel.getString(), x + 4, y + 22, Draw.DIM);
        field(at, y + 19, 40, newDay, focused && typing == newDay, () -> typing = newDay);
        fit(label("optional", day).getString(), at + 44, y + 22, x + w - 4 - at - 44, Draw.DIM);
        Draw.text(g, font, label("statement").getString(), x + 4, y + 35, Draw.DIM);
        textTop = y + 45;
        int bottom = y + h - 28;
        area(x + 3, textTop, w - 6, bottom - textTop, () -> {
            typing = newText;
            selecting = true;
        });
        Draw.box(g, x + 3, textTop, w - 6, bottom - textTop, Draw.DEEP,
                focused && typing == newText ? Draw.ACCENT : Draw.LINE);
        newText.render(g, font, x + 7, textTop + 2, w - 14, bottom - textTop - 4, focused && typing == newText, Draw.INK);
        flow(x + 3, y + h - 25, x + w - 3);
        flowButton(label("create"), this::create);
        flowButton(label("cancel"), this::back);
    }

    @Override
    void click(MouseButtonEvent event, boolean doubleClick) {
        selecting = false;
        super.click(event, doubleClick);
        if (selecting) {
            newText.click(event.x(), event.y() - 2, event.hasShiftDown());
        }
    }

    @Override
    void drag(double px, double py) {
        if (view == View.NEW && typing == newText && py >= textTop) {
            newText.drag(px, py - 2);
        }
    }

    private boolean writing() {
        if (view == View.NEW) {
            return true;
        }
        return view == View.DETAIL && (teacher ? !chosen.isEmpty() : !closed);
    }

    @Override
    boolean key(KeyEvent event) {
        if (!writing()) {
            return false;
        }
        boolean enter = event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER;
        if (event.key() == InputConstants.KEY_TAB && view == View.NEW) {
            typing = typing == newTitle ? newDay : typing == newDay ? newText : newTitle;
        } else if (event.key() == InputConstants.KEY_TAB && teacher) {
            typing = typing == grade ? comment : grade;
        } else if (enter && view == View.DETAIL) {
            if (teacher) {
                grade();
            } else {
                submit();
            }
        } else {
            return typing.key(event);
        }
        return true;
    }

    @Override
    void type(CharacterEvent event) {
        if (writing()) {
            typing.type(event.codepoint());
        }
    }

    @Override
    void scroll(double px, double py, int rows) {
        if (view == View.NEW) {
            newText.scroll(rows);
        } else {
            first = Math.max(0, first + rows);
        }
    }
}
