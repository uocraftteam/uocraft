package com.github.uocraftteam.uocraft.os.kernel;

import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.github.uocraftteam.uocraft.os.shell.Node;
import com.github.uocraftteam.uocraft.os.shell.ParseException;
import com.github.uocraftteam.uocraft.os.shell.Parser;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The lines of {@code /etc/crontab}: {@code every <seconds> <command>} or {@code at <hh:mm> <command>}, the latter
 * in the time of the world. What they print goes to {@value #LOG}.
 */
final class Cron {
    static final String TABLE = "/etc/crontab";
    static final String LOG = "/tmp/cron.log";
    private static final Pattern EVERY = Pattern.compile("every[ \\t]{1,8}(\\d{1,6})[ \\t]{1,8}(\\S.*)");
    private static final Pattern AT = Pattern.compile("at[ \\t]{1,8}(\\d\\d?):(\\d\\d)[ \\t]{1,8}(\\S.*)");

    private static final class Job {
        /** Ticks between runs, or 0 for a time of day. */
        long period;
        int minute;
        String command = "";
        Node.@Nullable Seq script;
        long next;
        long lastMinute = Long.MIN_VALUE;
        @Nullable Proc running;
    }

    /** The content the jobs were read from. */
    private @Nullable String source;
    private final List<Job> jobs = new ArrayList<>();

    void tick(Kernel kernel) {
        FileSystem files = kernel.files();
        String content = files.isFile(TABLE) ? files.read(TABLE) : null;
        if (content != source) {
            source = content;
            read(kernel, content == null ? "" : content);
        }
        for (Job job : jobs) {
            if (!due(kernel, job) || job.script == null || job.running != null && job.running.exit == null) {
                continue;
            }
            job.running = kernel.scheduled(job.script, job.command, kernel.log(LOG));
        }
    }

    private static boolean due(Kernel kernel, Job job) {
        if (job.period > 0) {
            long now = kernel.host().time();
            if (now < job.next) {
                return false;
            }
            job.next = now + job.period;
            return true;
        }
        // Minutes since the start of the world, counted from midnight
        long ticks = kernel.host().clock() + 6000;
        long minute = Math.floorDiv(ticks * 1440, 24000);
        if (Math.floorMod(minute, 1440) != job.minute || minute == job.lastMinute) {
            return false;
        }
        job.lastMinute = minute;
        return true;
    }

    private void read(Kernel kernel, String content) {
        jobs.clear();
        int number = 0;
        for (String raw : content.split("\n")) {
            number++;
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            Job job = parse(line);
            String error = job == null ? "expected 'every <seconds> <command>' or 'at <hh:mm> <command>'" : null;
            if (job != null && jobs.size() >= Limits.MAX_CRON_JOBS) {
                error = "too many lines, the limit is " + Limits.MAX_CRON_JOBS;
            }
            if (error == null) {
                try {
                    job.script = Parser.parse(job.command);
                } catch (ParseException e) {
                    error = e.getMessage();
                }
            }
            if (error != null) {
                kernel.log(LOG).write(TABLE + ": line " + number + ": " + error + "\n");
                continue;
            }
            job.next = kernel.host().time() + job.period;
            jobs.add(job);
        }
    }

    private static @Nullable Job parse(String line) {
        Job job = new Job();
        var every = EVERY.matcher(line);
        if (every.matches()) {
            job.period = Math.max(1, Integer.parseInt(every.group(1))) * 20L;
            job.command = every.group(2);
            return job;
        }
        var at = AT.matcher(line);
        if (at.matches()) {
            int hour = Integer.parseInt(at.group(1));
            int minute = Integer.parseInt(at.group(2));
            if (hour < 24 && minute < 60) {
                job.minute = hour * 60 + minute;
                job.command = at.group(3);
                return job;
            }
        }
        return null;
    }
}
