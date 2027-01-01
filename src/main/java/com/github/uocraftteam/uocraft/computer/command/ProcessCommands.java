package com.github.uocraftteam.uocraft.computer.command;

import com.github.uocraftteam.uocraft.computer.kernel.Proc;

import java.util.List;

final class ProcessCommands {
    private static final double MAX_SLEEP = 3600;

    private ProcessCommands() {
    }

    static void register() {
        Commands.stateful("sleep", Sleep::new);
        Commands.add("ps", context -> {
            context.print("  PID  PPID TTY USER             CMD");
            for (Proc process : context.kernel().processes()) {
                context.print(String.format("%5d %5d %3s %-16s %s", process.pid, process.parentPid(),
                        process.tty == 0 ? "?" : process.tty, process.user.name(), process.command));
            }
            return 0;
        });
        Commands.add("jobs", context -> {
            for (Proc process : context.kernel().processes()) {
                if (process.job() != 0 && process.parentPid() == context.task().process.pid) {
                    context.print("[" + process.job() + "]  " + process.pid + " Running  " + process.command + " &");
                }
            }
            return 0;
        });
        Commands.add("kill", ProcessCommands::kill);
        Commands.stateful("wait", Wait::new);
        Commands.add("reboot", context -> {
            if (!context.machine().isAdmin(context.user())) {
                context.error("Permission denied");
                return 1;
            }
            context.kernel().boot();
            return 0;
        });
    }

    private static int kill(Context context) {
        List<String> targets = context.arguments().stream().filter(argument -> !argument.startsWith("-")).toList();
        if (targets.isEmpty()) {
            context.error("usage: kill pid|%job...");
            return 2;
        }
        int status = 0;
        for (String target : targets) {
            Proc process = null;
            try {
                process = target.startsWith("%")
                        ? context.kernel().job(context.task().process, Integer.parseInt(target.substring(1)))
                        : context.kernel().process(Integer.parseInt(target));
            } catch (NumberFormatException e) {
                context.error(target + ": arguments must be process or job IDs");
                status = 1;
                continue;
            }
            if (process == null) {
                context.error("(" + target + ") - No such process");
                status = 1;
            } else if (!context.kernel().mayKill(context.user(), process)) {
                context.error("(" + target + ") - Operation not permitted");
                status = 1;
            } else {
                context.kernel().kill(process, 143);
            }
        }
        return status;
    }

    private static final class Sleep implements Command {
        private long wake = -1;

        @Override
        public int step(Context context) {
            if (wake < 0) {
                double seconds = -1;
                try {
                    if (context.arguments().size() == 1) {
                        seconds = Double.parseDouble(context.arguments().getFirst());
                    }
                } catch (NumberFormatException ignored) {
                    // Reported below
                }
                if (!(seconds >= 0)) {
                    context.error("usage: sleep seconds");
                    return 1;
                }
                // At least one tick, so that a loop with sleep 0 does not spin
                wake = context.machine().time() + Math.max(1, Math.round(Math.min(seconds, MAX_SLEEP) * 20));
            }
            return context.machine().time() < wake ? WAIT : 0;
        }
    }

    /** Waits for the background processes of this shell. */
    private static final class Wait implements Command {
        @Override
        public int step(Context context) {
            boolean running = context.kernel().processes().stream()
                    .anyMatch(process -> process.background && process.parentPid() == context.task().process.pid);
            return running ? WAIT : 0;
        }
    }
}
