package com.github.uocraftteam.uocraft.os.command;

import java.util.Map;

/** {@code man}: one short page per command. */
final class Manual {
    private static final Map<String, String> PAGES = Map.ofEntries(
            page("ls", "ls [-al1] [path...] - list files"),
            page("cd", "cd [dir] - change directory"),
            page("pwd", "pwd - print the current directory"),
            page("cat", "cat [file...] - print files"),
            page("mkdir", "mkdir [-p] dir... - make directories"),
            page("rmdir", "rmdir dir... - remove empty directories"),
            page("touch", "touch file... - create empty files"),
            page("rm", "rm [-rf] path... - remove files; -r for directories"),
            page("cp", "cp [-r] from... to - copy"),
            page("mv", "mv from... to - move or rename"),
            page("find", "find [dir] [-name pattern] - list everything inside dir; the pattern takes * and ?"),
            page("echo", "echo [-n] words... - print words"),
            page("grep", "grep [-vinc] text [file...] - lines containing the text; ^ and $ anchor it"),
            page("wc", "wc [-lwc] [file...] - count lines, words and characters"),
            page("head", "head [-n N] [file...] - first lines"),
            page("tail", "tail [-n N] [file...] - last lines"),
            page("seq", "seq [first] last - print numbers"),
            page("sort", "sort [-rnu] [file...] - sort lines; -n as numbers, -r reversed, -u without repeats"),
            page("uniq", "uniq [-c] [file...] - drop repeated neighbour lines; -c counts them"),
            page("cut", "cut -f N [-d c] | -c N-M [file...] - keep one field or some characters"),
            page("tr", "tr [-d] set1 [set2] - replace or delete characters; a-z ranges work"),
            page("read", "read name... - read a line into variables"),
            page("test", "test expression, or [ expression ] - check files, text and numbers"),
            page("sleep", "sleep seconds - wait"),
            page("ps", "ps - list processes"),
            page("jobs", "jobs - list background jobs of this terminal"),
            page("kill", "kill pid|%job - stop a process"),
            page("wait", "wait [pid] - wait for background processes"),
            page("reboot", "reboot - restart and run /etc/rc.local"),
            page("send", "send <host|all> <port> <text> - send a message"),
            page("recv", "recv [-s] [-t secs] <port> - wait for a message; -s shows who sent it"),
            page("hosts", "hosts - computers of the same server"),
            page("hostname", "hostname [name] - show or change the name"),
            page("redstone", "redstone get <side> | set <side> <0-15>"),
            page("sensor", "sensor [hour|time|weather|light|players] - read the world around"),
            page("beep", "beep [0-24] - play a tone, at most twice a second"),
            page("date", "date - day and time of the world"),
            page("pkg", "pkg list | publish <script.sh> [description] | install <name> | remove <name>\n"
                    + "install copies a program to ~/bin and never runs it"),
            page("history", "history - typed lines"),
            page("clear", "clear - clear the screen"),
            page("whoami", "whoami - your user name"),
            page("case", "case word in pattern|other) commands ;; *) commands ;; esac"),
            page("function", "name() { commands; } - define; $1 $2 are its arguments, local and return work inside"),
            page("crontab", "/etc/crontab lines: every <seconds> <command> | at <hh:mm> <command>\n"
                    + "output goes to /tmp/cron.log"),
            page("man", "man <command> - this help; see also help"));

    private Manual() {
    }

    private static Map.Entry<String, String> page(String name, String text) {
        return Map.entry(name, text);
    }

    static int show(Context context) {
        if (context.arguments().size() != 1) {
            context.error("usage: man <command>");
            return 1;
        }
        String page = PAGES.get(context.arguments().getFirst());
        if (page == null) {
            context.error("no manual entry for " + context.arguments().getFirst());
            return 1;
        }
        context.print(page);
        return 0;
    }
}
