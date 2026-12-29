package com.github.uocraftteam.uocraft.computer;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/** The pages of "man": usage and one line or two about each command. */
final class Manual {
    private static final Map<String, List<String>> PAGES = Map.ofEntries(
            page("help", "help", "Lists the commands."),
            page("man", "man command", "Explains a command."),
            page("ls", "ls [-l] [-a] [path...]", "Lists a directory."),
            page("cd", "cd [dir]", "Changes directory. Without one, goes home."),
            page("pwd", "pwd", "Prints the current directory."),
            page("cat", "cat [file...]", "Prints files."),
            page("echo", "echo [-n] [text...]", "Prints text. With > or >> writes it to a file."),
            page("mkdir", "mkdir [-p] dir...", "Creates directories."),
            page("touch", "touch file...", "Creates empty files."),
            page("rm", "rm [-r] [-f] path...", "Removes. There is no trash."),
            page("cp", "cp [-r] from to", "Copies."),
            page("mv", "mv from to", "Moves or renames."),
            page("find", "find [dir] [-name pattern] [-type f|d]", "Searches by name; * and ? are wildcards."),
            page("grep", "grep [-i] [-v] [-n] text [file...]", "Prints the lines that contain a text."),
            page("wc", "wc [-l] [-w] [-c] [file...]", "Counts lines, words and characters."),
            page("head", "head [-n N] [file...]", "Prints the first lines."),
            page("sort", "sort [-r] [-n] [-u] [file...]", "Sorts lines; -n by number."),
            page("uniq", "uniq [-c] [-d] [file...]", "Joins equal consecutive lines."),
            page("cut", "cut -d C -f LIST | -c LIST [file...]", "Keeps some fields or characters: 1,3-5."),
            page("tr", "tr SET1 SET2 | tr -d SET", "Replaces or deletes characters of a pipe."),
            page("clear", "clear", "Clears the terminal."),
            page("whoami", "whoami", "Prints your name."),
            page("hostname", "hostname [name]", "Shows or changes the name of the computer (owner)."),
            page("ip", "ip", "Shows the address of the computer."),
            page("ping", "ping host", "Checks that a machine answers."),
            page("arp", "arp", "Lists the machines and whether they are up."),
            page("nmap", "nmap [host]", "Shows the open services."),
            page("traceroute", "traceroute host", "Counts the cables up to a machine and lights them."),
            page("curl", "curl http://host/path", "Prints a page. http://gateway/ lists them."),
            page("scp", "scp [host:]file [host:]file", "Copies a file between computers."),
            page("ssh", "ssh host", "Controls another computer, if it lets you."),
            page("exit", "exit", "Leaves the remote computer."),
            page("sshd", "sshd [status|on|off|allow player|deny player]", "Who can log in (owner)."),
            page("msg", "msg host|all text", "Sends a message."),
            page("mesg", "mesg [y|n]", "Whether this computer takes messages (owner)."));

    private Manual() {
    }

    private static Map.Entry<String, List<String>> page(String name, String usage, String description) {
        return Map.entry(name, List.of("usage: " + usage, "  " + description));
    }

    static @Nullable List<String> page(String command) {
        return PAGES.get(command);
    }

    static List<String> commands() {
        return PAGES.keySet().stream().sorted().toList();
    }
}
