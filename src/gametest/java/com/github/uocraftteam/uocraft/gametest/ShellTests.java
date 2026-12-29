package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.os.Host;
import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.github.uocraftteam.uocraft.os.kernel.Kernel;
import com.github.uocraftteam.uocraft.os.kernel.Terminal;
import net.minecraft.gametest.framework.GameTestHelper;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The interpreter and the process table, on their own: no blocks, the clock is moved by hand. */
final class ShellTests {
    private ShellTests() {
    }

    static void addTests() {
        ModGameTests.add("shell/expansions_and_quoting", ShellTests::expansions);
        ModGameTests.add("shell/control_flow", ShellTests::controlFlow);
        ModGameTests.add("shell/pipes_and_redirections", ShellTests::pipes);
        ModGameTests.add("shell/files_and_unix_errors", ShellTests::files);
        ModGameTests.add("shell/scripts_and_parameters", ShellTests::scripts);
        ModGameTests.add("shell/sleep_and_read_suspend", ShellTests::suspend);
        ModGameTests.add("shell/endless_loop_is_bounded_and_interruptible", ShellTests::endless);
        ModGameTests.add("shell/jobs_ps_and_kill", ShellTests::jobs);
        ModGameTests.add("shell/limits_hold", ShellTests::limits);
        ModGameTests.add("shell/syntax_errors", ShellTests::syntax);
        ModGameTests.add("shell/rc_local_runs_at_boot", ShellTests::boot);
        ModGameTests.add("shell/functions_local_return_and_case", ShellTests::functions);
        ModGameTests.add("shell/syntax_errors_give_the_line", ShellTests::errorLines);
        ModGameTests.add("shell/sort_uniq_find_cut_tr_man", ShellTests::tools);
        ModGameTests.add("shell/tab_completion", ShellTests::completion);
        ModGameTests.add("shell/ctrl_c_reaches_what_a_script_left", ShellTests::orphans);
        ModGameTests.add("shell/crontab", ShellTests::crontab);
        ModGameTests.add("shell/packages", ShellTests::packages);
        ModGameTests.add("shell/sensor_and_beep", ShellTests::devices);
    }

    /** A computer with no world around it. */
    private static final class Machine implements Host {
        long time;
        final List<String> history = new ArrayList<>();
        final FileSystem files = new FileSystem();
        final Kernel kernel = new Kernel(this, files, history);
        final Terminal terminal = kernel.openTerminal();
        int[] redstone = new int[6];
        long clock;
        int beeps;
        private long beeped = -Limits.BEEP_INTERVAL;
        /** The library of a server, or null without network. */
        @Nullable Map<String, Package> library;
        private int mostWork;

        void tick(int ticks) {
            for (int i = 0; i < ticks; i++) {
                time++;
                clock++;
                kernel.cron();
                mostWork = Math.max(mostWork, kernel.run(Limits.COMPUTER_BUDGET));
            }
        }

        /** Types a line and waits for the prompt, or gives up after some time. */
        String type(String line) {
            int before = terminal.screen().length();
            kernel.type(terminal.id(), line);
            tick(1);
            for (int i = 0; i < 400 && kernel.busy(terminal); i++) {
                tick(1);
            }
            return terminal.screen().substring(before);
        }

        /** Runs a script and returns everything it printed. */
        String script(String source) {
            files.write("/tmp/test.sh", source);
            type("sh /tmp/test.sh > /tmp/out 2>&1");
            return files.read("/tmp/out");
        }

        @Override
        public @Nullable List<Package> packages() {
            return library == null ? null : List.copyOf(library.values());
        }

        @Override
        public @Nullable String publish(String name, String description, String script) {
            if (library == null) {
                return "Network is unreachable";
            }
            library.put(name, new Package(name, "pc-test", 1, description, script, true));
            return null;
        }

        @Override
        public @Nullable String unpublish(String name) {
            return library != null && library.remove(name) != null ? null : name + ": no such program";
        }

        @Override
        public @Nullable String sensor(String name) {
            return name.equals("hour") ? "20" : "0";
        }

        @Override
        public boolean beep(int tone) {
            if (time - beeped < Limits.BEEP_INTERVAL) {
                return false;
            }
            beeped = time;
            beeps++;
            return true;
        }

        @Override
        public long clock() {
            return clock;
        }

        @Override
        public long time() {
            return time;
        }

        @Override
        public String date() {
            return "Day 1 06:00";
        }

        @Override
        public String hostname() {
            return "pc-test";
        }

        @Override
        public @Nullable String setHostname(String name) {
            return "not here";
        }

        @Override
        public boolean online() {
            return false;
        }

        @Override
        public List<String> peers() {
            return List.of();
        }

        @Override
        public @Nullable String send(String target, int port, String text) {
            return "offline";
        }

        @Override
        public @Nullable Message receive(int port) {
            return null;
        }

        @Override
        public int side(String name) {
            return name.equals("back") ? 0 : -1;
        }

        @Override
        public int redstoneInput(int side) {
            return redstone[side];
        }

        @Override
        public int redstoneOutput(int side) {
            return redstone[side];
        }

        @Override
        public boolean setRedstone(int side, int power) {
            redstone[side] = power;
            return true;
        }
    }

    private static void check(GameTestHelper helper, Machine machine, String script, String expected) {
        String output = machine.script(script);
        helper.assertTrue(output.equals(expected),
                "script <" + script + "> printed <" + output + "> instead of <" + expected + ">");
    }

    private static void contains(GameTestHelper helper, String text, String expected) {
        helper.assertTrue(text.contains(expected), "expected <" + expected + "> in <" + text + ">");
    }

    private static void expansions(GameTestHelper helper) {
        Machine pc = new Machine();
        check(helper, pc, "a=world; echo hello $a \"$a  x\" '$a' \\$a ${a}s", "hello world world  x $a $a worlds\n");
        check(helper, pc, "a='1   2'; echo $a; echo \"$a\"", "1 2\n1   2\n");
        check(helper, pc, "echo $((2 + 3 * 4)) $(( (2+3)*4 )) $((7 % 4)) $((-3 + 1))", "14 20 3 -2\n");
        check(helper, pc, "n=5; n=$((n + 1)); echo $n $(($n > 3 && n < 10))", "6 1\n");
        check(helper, pc, "x=$(echo a; echo b); echo \"$x\"; echo $(echo $(echo deep))", "a\nb\ndeep\n");
        check(helper, pc, "false; echo $?; true; echo $?; nothing; echo $?", "1\n0\nsh: nothing: command not found\n127\n");
        check(helper, pc, "echo ${missing:-fallback} \"${missing}\" end", "fallback  end\n");
        check(helper, pc, "cd /usr/share/examples; echo *.sh; echo '*.sh' nothing*", "bell.sh chat.sh clock.sh night.sh switch.sh welcome.sh\n*.sh nothing*\n");
        check(helper, pc, "echo ~ ~/x # a comment", "/home/student /home/student/x\n");
        check(helper, pc, "v=$(cd /tmp; pwd); echo $v; pwd", "/tmp\n/home/student\n");
        helper.succeed();
    }

    private static void controlFlow(GameTestHelper helper) {
        Machine pc = new Machine();
        check(helper, pc, "if [ 1 -eq 2 ]; then echo a; elif test abc = abc; then echo b; else echo c; fi", "b\n");
        check(helper, pc, "i=0\nwhile [ $i -lt 3 ]\ndo\n echo $i\n i=$((i+1))\ndone", "0\n1\n2\n");
        check(helper, pc, "i=0; until [ $i = 2 ]; do i=$((i+1)); done; echo $i", "2\n");
        check(helper, pc, "for x in a b \"c d\"; do echo \"<$x>\"; done", "<a>\n<b>\n<c d>\n");
        check(helper, pc, "for x in 1 2 3 4; do if [ $x = 2 ]; then continue; fi; if [ $x = 4 ]; then break; fi; echo $x; done", "1\n3\n");
        check(helper, pc, "for a in 1 2; do for b in 1 2; do continue 2; done; echo no; done; echo yes", "yes\n");
        check(helper, pc, "true && echo and || echo no; false && echo no; false || echo or; ! false && echo not", "and\nor\nnot\n");
        check(helper, pc, "{ echo a; echo b; } | wc -l; (x=1; exit 3); echo $? \"$x\"", "2\n3 \n");
        check(helper, pc, "echo start; exit 4; echo never", "start\n");
        helper.assertValueEqual(pc.type("sh /tmp/test.sh; echo $?").contains("\n4\n"), true, "exit status of a script");
        check(helper, pc, "[ -d /tmp ] && [ ! -f /tmp ] && [ -e /etc/rc.local ] && echo ok", "ok\n");
        helper.succeed();
    }

    private static void pipes(GameTestHelper helper) {
        Machine pc = new Machine();
        check(helper, pc, "echo one > f; echo two >> f; echo three >> f; cat f", "one\ntwo\nthree\n");
        check(helper, pc, "cat f | grep t | wc -l; grep -v t f; grep -n ^th f; grep -c e f", "2\none\n3:three\n2\n");
        check(helper, pc, "cat f | head -n 2; head -1 f; tail -n 1 f", "one\ntwo\none\nthree\n");
        check(helper, pc, "wc < f; seq 3 | wc -w", "3 3 14\n3\n");
        check(helper, pc, "while read line; do echo \"[$line]\"; done < f", "[one]\n[two]\n[three]\n");
        check(helper, pc, "for x in 1 2; do echo $x; done > g; cat g", "1\n2\n");
        check(helper, pc, "cat missing 2> err; cat err; echo oops >&2", "cat: missing: No such file or directory\noops\n");
        // A writer of more than a pipe holds waits for the reader, and stops when the reader leaves
        check(helper, pc, "seq 100000 | head -n 2", "1\n2\n");
        check(helper, pc, "seq 3000 | wc -l", "3000\n");
        check(helper, pc, "echo x > /dev/null; cat /dev/null; echo done", "done\n");
        helper.succeed();
    }

    private static void files(GameTestHelper helper) {
        Machine pc = new Machine();
        pc.type("mkdir -p a/b; cd a; touch b/f; cp b/f g; mv g h; cd ~");
        check(helper, pc, "cd a; ls | cat; ls b; pwd; cd ..; pwd", "b\nh\nf\n/home/student/a\n/home/student\n");
        contains(helper, pc.type("cd /nowhere"), "cd: /nowhere: No such file or directory");
        contains(helper, pc.type("cat /tmp"), "cat: /tmp: Is a directory");
        contains(helper, pc.type("rm /home/student/a"), "rm: /home/student/a: Is a directory");
        contains(helper, pc.type("mkdir /tmp"), "mkdir: /tmp: File exists");
        contains(helper, pc.type("echo x > /usr/x"), "sh: /usr/x: Read-only file system");
        contains(helper, pc.type("rm -r /home/student/a; ls /home/student/a"), "ls: cannot access '/home/student/a': No such file or directory");
        contains(helper, pc.type("cd ~; pwd"), "\n/home/student\n");
        helper.assertTrue(pc.history.contains("cd ~; pwd"), "history");
        contains(helper, pc.type("whoami; hostname"), "student\npc-test\n");
        contains(helper, pc.type("send other 1 hi"), "send: Network is unreachable");
        contains(helper, pc.type("recv 1"), "recv: Network is unreachable");

        FileSystem copy = new FileSystem();
        pc.files.mkdir("/tmp/kept");
        pc.files.write("/tmp/kept/file", "text\n");
        copy.load(pc.files.save());
        helper.assertValueEqual(copy.read("/tmp/kept/file"), "text\n", "a saved file");
        helper.assertValueEqual(copy.save(), pc.files.save(), "the whole disk");
        helper.succeed();
    }

    private static void scripts(GameTestHelper helper) {
        Machine pc = new Machine();
        pc.files.write("/home/student/args.sh", "#!/bin/sh\necho $# $1 \"$2\"\nfor a in \"$@\"; do echo \"($a)\"; done\nshift\necho $1\nexit 7\n");
        check(helper, pc, "./args.sh one 'two words'; echo $?", "2 one two words\n(one)\n(two words)\ntwo words\n7\n");
        check(helper, pc, "x=1; export y=2; echo 'echo \"$x-$y\"' > env.sh; sh env.sh; . ./env.sh", "-2\n1-2\n");
        check(helper, pc, "sh none.sh", "sh: none.sh: No such file or directory\n");
        helper.succeed();
    }

    private static void suspend(GameTestHelper helper) {
        Machine pc = new Machine();
        pc.kernel.type(1, "echo a; sleep 2; echo b");
        pc.tick(20);
        contains(helper, pc.terminal.screen(), "\na\n");
        helper.assertTrue(!pc.terminal.screen().contains("\nb\n"), "still sleeping");
        pc.tick(30);
        contains(helper, pc.terminal.screen(), "\nb\n");

        pc.kernel.type(1, "read x y; echo \"$y $x\"");
        pc.tick(10);
        helper.assertTrue(pc.kernel.busy(pc.terminal), "waiting for a line");
        contains(helper, pc.type("first second third"), "second third first\n");

        pc.kernel.type(1, "cat");
        pc.tick(3);
        pc.kernel.type(1, "typed");
        pc.tick(3);
        pc.kernel.endInput(1);
        pc.tick(3);
        helper.assertTrue(!pc.kernel.busy(pc.terminal), "Ctrl+D ends cat");
        contains(helper, pc.terminal.screen(), "cat\ntyped\ntyped\n");
        helper.succeed();
    }

    private static void endless(GameTestHelper helper) {
        Machine pc = new Machine();
        pc.kernel.type(1, "while true; do :; done");
        pc.tick(100);
        helper.assertTrue(pc.kernel.busy(pc.terminal), "still looping");
        helper.assertTrue(pc.mostWork <= Limits.COMPUTER_BUDGET + 100, "work in a tick: " + pc.mostWork);
        pc.kernel.interrupt(1);
        helper.assertTrue(!pc.kernel.busy(pc.terminal), "Ctrl+C");
        contains(helper, pc.type("echo $?"), "130\n");

        // Printing forever only keeps the end of the screen
        pc.kernel.type(1, "while true; do echo spam; done | grep spam");
        pc.tick(300);
        helper.assertTrue(pc.terminal.screen().length() <= Limits.SCROLLBACK, "scrollback");
        pc.kernel.interrupt(1);
        helper.assertValueEqual(pc.kernel.processes().size(), 1, "processes after Ctrl+C");

        // Ctrl+C also reaches a script and what it launched
        pc.files.write("/tmp/loop.sh", "while true; do sleep 1; done &\nwhile true; do :; done\n");
        pc.kernel.type(1, "sh /tmp/loop.sh");
        pc.tick(20);
        helper.assertValueEqual(pc.kernel.processes().size(), 3, "shell, script and its job");
        pc.kernel.interrupt(1);
        helper.assertValueEqual(pc.kernel.processes().size(), 1, "processes after Ctrl+C on a script");
        helper.succeed();
    }

    private static void jobs(GameTestHelper helper) {
        Machine pc = new Machine();
        contains(helper, pc.type("sleep 100 &"), "[1] 101\n");
        contains(helper, pc.type("jobs"), "[1]  101 Running  sleep 100 &");
        contains(helper, pc.type("ps"), "  101   100   1 sleep 100");
        contains(helper, pc.type("kill %1"), "[1]+ Exit 143  sleep 100");
        contains(helper, pc.type("kill 999"), "kill: (999) - No such process");
        contains(helper, pc.type("sleep 0.2 & wait; echo over"), "over\n");
        pc.files.write("/tmp/bg.sh", "sleep 100\n");
        pc.type("sh /tmp/bg.sh &");
        helper.assertValueEqual(pc.kernel.processes().size(), 2, "a script in the background is one process");
        pc.type("kill %1");
        pc.type("sleep 100 &");
        pc.kernel.interrupt(1);
        helper.assertValueEqual(pc.kernel.processes().size(), 2, "a job survives Ctrl+C");
        pc.kernel.closeTerminal(1);
        helper.assertValueEqual(pc.kernel.terminals().size(), 0, "terminals");
        helper.succeed();
    }

    private static void limits(GameTestHelper helper) {
        Machine pc = new Machine();
        contains(helper, pc.script("a=x; while true; do a=$a$a; done"), "out of memory");
        contains(helper, pc.script("while true; do echo 0123456789012345678901234567890123456789 >> big; done"), "File too large");
        helper.assertTrue(pc.files.read("/home/student/big").length() <= Limits.MAX_FILE_SIZE, "file size");
        contains(helper, pc.script("i=0; while true; do i=$((i+1)); echo > n$i || exit 1; done"), "No space left on device");
        helper.assertTrue(pc.files.save().size() <= Limits.MAX_FILES + 4, "number of files: " + pc.files.save().size());

        pc = new Machine();
        pc.files.write("/tmp/bomb.sh", "sh /tmp/bomb.sh & sh /tmp/bomb.sh\n");
        pc.type("sh /tmp/bomb.sh");
        helper.assertTrue(pc.kernel.processes().size() <= Limits.MAX_PROCESSES, "process table");
        // A table full of processes does not stop a reboot
        pc.kernel.boot();
        helper.assertValueEqual(pc.kernel.processes().size(), 0, "processes after a reboot");

        pc = new Machine();
        contains(helper, pc.script("echo $(seq 100000)"), "too large");
        contains(helper, pc.script("echo " + "$(".repeat(200) + ")".repeat(200)), "nesting too deep");
        contains(helper, pc.script("(".repeat(500)), "nesting too deep");
        contains(helper, pc.script("echo $((" + "-".repeat(500) + "1))"), "too deep");
        contains(helper, pc.script("echo $((1/0))"), "division by zero");
        helper.succeed();
    }

    private static void syntax(GameTestHelper helper) {
        Machine pc = new Machine();
        contains(helper, pc.type("fi"), "sh: syntax error near unexpected token 'fi'");
        contains(helper, pc.type("echo a |;"), "sh: syntax error near unexpected token ';'");
        // An unfinished command asks for more lines
        contains(helper, pc.type("for i in 1 2"), "> ");
        pc.type("do echo n$i");
        contains(helper, pc.type("done"), "n1\nn2\n");
        contains(helper, pc.type("echo \"two"), "> ");
        contains(helper, pc.type("lines\""), "two\nlines\n");
        helper.succeed();
    }

    private static void boot(GameTestHelper helper) {
        Machine pc = new Machine();
        pc.files.write("/etc/rc.local", "echo booted\nwhile true; do sleep 1; done\n");
        pc.kernel.boot();
        pc.tick(5);
        helper.assertValueEqual(pc.kernel.terminals().size(), 0, "terminals after a reboot");
        helper.assertValueEqual(pc.kernel.processes().size(), 1, "the service");
        helper.assertValueEqual(pc.files.read(Kernel.BOOT_LOG), "booted\n", "boot log");
        helper.succeed();
    }

    private static void functions(GameTestHelper helper) {
        Machine pc = new Machine();
        check(helper, pc, "greet() { echo \"hi $1 ($#)\"; }\ngreet ann; echo $#", "hi ann (1)\n0\n");
        check(helper, pc, "f() { return 3; echo never; }; f; echo $?", "3\n");
        check(helper, pc, "function g { local x=in y; x=$x-changed; echo $x; }; x=out; g; echo $x \"<$y>\"", "in-changed\nout <>\n");
        check(helper, pc, "f() { for i in 1 2; do while true; do return $i; done; done; }; f; echo $?", "1\n");
        check(helper, pc, "fact() { if [ $1 -le 1 ]; then echo 1; else echo $(( $1 * $(fact $(($1 - 1))) )); fi; }; fact 5", "120\n");
        check(helper, pc, "f() { echo a; echo b; }; f | wc -l; v=$(f); echo $v", "2\na b\n");
        check(helper, pc, "for x in apple banana.txt 7 '*' z; do case $x in a*) echo A;; *.txt|7) echo B;; '*') echo star;; ?) echo C;; *) echo D;; esac; done", "A\nB\nB\nstar\nC\n");
        check(helper, pc, "case x in y) echo no;; esac; echo $?", "0\n");
        check(helper, pc, "p='a*'; case abc in \"$p\") echo quoted;; $p) echo pattern;; esac", "pattern\n");
        contains(helper, pc.script("return 1"), "can only 'return' from a function");
        contains(helper, pc.script("local x=1"), "can only be used in a function");
        contains(helper, pc.script("r() { r; }; r"), "recursion");
        contains(helper, pc.script("r() { echo $(r); }; r"), "too");
        helper.assertTrue(pc.kernel.processes().size() == 1, "nothing left over");
        StringBuilder many = new StringBuilder();
        for (int i = 0; i <= Limits.MAX_FUNCTIONS; i++) {
            many.append("f").append(i).append("() { :; }\n");
        }
        contains(helper, pc.script(many.toString()), "too many functions");
        helper.succeed();
    }

    private static void errorLines(GameTestHelper helper) {
        Machine pc = new Machine();
        contains(helper, pc.script("echo one\necho two\nfi\n"), "line 3: syntax error near unexpected token 'fi'");
        contains(helper, pc.script("echo \"open\n\n"), "line 1: unterminated quoted string");
        contains(helper, pc.script("x=1\ncase $x in\n 1) echo ;;\n"), "line 3: unexpected end of file");
        contains(helper, pc.script("f() echo\n"), "line 1: syntax error");
        helper.succeed();
    }

    private static void tools(GameTestHelper helper) {
        Machine pc = new Machine();
        pc.files.write("/tmp/l", "10 b\n9 a\n10 b\n2 c\n");
        check(helper, pc, "sort /tmp/l; sort -n -r -u /tmp/l", "10 b\n10 b\n2 c\n9 a\n10 b\n9 a\n2 c\n");
        check(helper, pc, "sort /tmp/l | uniq -c", "2 10 b\n1 2 c\n1 9 a\n");
        check(helper, pc, "head -n 2 /tmp/l | cut -d ' ' -f 2; echo abcdef | cut -c 2-4; echo a:b | cut -d: -f3", "b\na\nbcd\n\n");
        check(helper, pc, "echo hello | tr a-z A-Z; echo banana | tr -d an", "HELLO\nb\n");
        check(helper, pc, "echo hello | tr -d \uFF80-\uFFFF", "hello\n");
        check(helper, pc, "mkdir -p /tmp/d/e; touch /tmp/d/e/x.sh /tmp/d/y; find /tmp/d; find /tmp/d -name '*.sh'",
                "/tmp/d\n/tmp/d/e\n/tmp/d/e/x.sh\n/tmp/d/y\n/tmp/d/e/x.sh\n");
        contains(helper, pc.script("cut /tmp/l"), "usage: cut");
        contains(helper, pc.script("tr a"), "usage: tr");
        contains(helper, pc.script("sort /usr/nothing"), "No such file");
        contains(helper, pc.script("seq 100000 | sort"), "input too large");
        contains(helper, pc.type("man grep"), "grep [-vinc]");
        contains(helper, pc.type("man nothing"), "no manual entry");
        helper.succeed();
    }

    private static void completion(GameTestHelper helper) {
        Machine pc = new Machine();
        pc.type("mkdir docs bin; touch docs/notes.txt docs/next.txt bin/hello; greet() { :; }");
        helper.assertValueEqual(pc.kernel.complete(1, "hostn"), List.of("hostname "), "command");
        helper.assertValueEqual(pc.kernel.complete(1, "echo a; hel"), List.of("echo a; hello ", "echo a; help "), "programs of PATH");
        helper.assertValueEqual(pc.kernel.complete(1, "gre"), List.of("greet ", "grep "), "functions");
        helper.assertValueEqual(pc.kernel.complete(1, "cat do"), List.of("cat docs/"), "directory");
        helper.assertValueEqual(pc.kernel.complete(1, "cat docs/n"), List.of("cat docs/next.txt ", "cat docs/notes.txt "), "files");
        helper.assertValueEqual(pc.kernel.complete(1, "ls /usr/share/ex"), List.of("ls /usr/share/examples/"), "absolute");
        helper.assertValueEqual(pc.kernel.complete(1, "cat nothing/x"), List.of(), "no such folder");
        helper.assertValueEqual(pc.kernel.complete(7, "l"), List.of(), "no such terminal");
        helper.assertValueEqual(pc.kernel.complete(1, "echo " + "a".repeat(1000) + "; l"), List.of(), "too long for a packet");
        pc.kernel.clearScreen(pc.terminal);
        helper.assertValueEqual(pc.terminal.screen(), "student@pc-test:~$ ", "after Ctrl+L");
        helper.succeed();
    }

    private static void orphans(GameTestHelper helper) {
        Machine pc = new Machine();
        pc.files.write("/tmp/leave.sh", "while true; do sleep 1; done &\necho gone\n");
        pc.type("sh /tmp/leave.sh");
        helper.assertValueEqual(pc.kernel.processes().size(), 2, "the shell and what the script left");
        pc.kernel.interrupt(1);
        helper.assertValueEqual(pc.kernel.processes().size(), 1, "Ctrl+C ends what was left behind");

        pc.type("sleep 100 &");
        pc.type("sh /tmp/leave.sh &");
        pc.kernel.interrupt(1);
        helper.assertValueEqual(pc.kernel.processes().size(), 3, "what was sent to the background on purpose stays");
        helper.succeed();
    }

    private static void crontab(GameTestHelper helper) {
        Machine pc = new Machine();
        pc.files.write("/etc/crontab", "# comment\nevery 2 echo tick >> /tmp/ticks\nat 06:10 echo ten >> /tmp/ten\nnonsense\nat 25:00 echo\nevery 1 )\n");
        pc.tick(170);
        helper.assertValueEqual(pc.files.read("/tmp/ticks"), "tick\ntick\ntick\ntick\n", "every two seconds");
        helper.assertValueEqual(pc.files.read("/tmp/ten"), "ten\n", "once at that time");
        String log = pc.files.read("/tmp/cron.log");
        contains(helper, log, "line 4: expected");
        contains(helper, log, "line 5: expected");
        contains(helper, log, "line 6: syntax error");
        // A job that does not end is not started again
        pc.files.write("/etc/crontab", "every 1 sleep 1000\n");
        pc.tick(100);
        helper.assertValueEqual(pc.kernel.processes().size(), 2, "one run at a time");
        // A new day runs the daily line again
        pc.kernel.boot();
        pc.files.write("/etc/crontab", "at 06:10 echo ten >> /tmp/ten\n");
        pc.clock = 24000;
        pc.tick(200);
        helper.assertValueEqual(pc.files.read("/tmp/ten"), "ten\nten\n", "the next day");
        pc.files.write("/etc/crontab", "every 1000 :\n".repeat(Limits.MAX_CRON_JOBS + 1));
        pc.tick(2);
        contains(helper, pc.files.read("/tmp/cron.log"), "too many lines");
        helper.succeed();
    }

    private static void packages(GameTestHelper helper) {
        Machine pc = new Machine();
        contains(helper, pc.type("pkg list"), "Network is unreachable");
        pc.library = new LinkedHashMap<>();
        pc.files.write("/tmp/hi.sh", "echo hi $1\n");
        contains(helper, pc.type("pkg publish /tmp/hi.sh says hi"), "published hi");
        contains(helper, pc.type("pkg list"), "hi v1 (pc-test) says hi");
        contains(helper, pc.type("pkg install hi"), "installed /home/student/bin/hi");
        helper.assertTrue(!pc.terminal.screen().contains("\nhi \n"), "installing does not run it");
        contains(helper, pc.type("hi you"), "\nhi you\n");
        contains(helper, pc.type("pkg install other"), "no such program");
        pc.files.write("/tmp/ls.sh", ":\n");
        contains(helper, pc.type("pkg publish /tmp/ls.sh"), "invalid name");
        contains(helper, pc.type("pkg publish /tmp/none.sh"), "No such file");
        pc.files.write("/tmp/big.sh", "#".repeat(Limits.MAX_PACKAGE_SIZE + 1));
        contains(helper, pc.type("pkg publish /tmp/big.sh"), "too large");
        contains(helper, pc.type("pkg remove hi"), "removed hi");
        contains(helper, pc.type("pkg nonsense"), "usage: pkg");
        helper.succeed();
    }

    private static void devices(GameTestHelper helper) {
        Machine pc = new Machine();
        pc.kernel.type(1, "sh /usr/share/examples/bell.sh");
        pc.tick(5);
        helper.assertValueEqual(pc.beeps, 1, "the second beep has to wait");
        helper.assertValueEqual(pc.redstone[0], 15, "the bell powers redstone");
        pc.tick(200);
        helper.assertValueEqual(pc.beeps, 4, "beeps");
        helper.assertValueEqual(pc.redstone[0], 0, "and stops");
        pc.kernel.type(1, "sh /usr/share/examples/night.sh");
        pc.tick(20);
        helper.assertValueEqual(pc.redstone[0], 15, "at eight in the evening the light is on");
        pc.kernel.interrupt(1);
        contains(helper, pc.type("beep 25"), "from 0 to 24");
        contains(helper, pc.type("sensor nothing"), "usage: sensor");
        contains(helper, pc.type("sensor"), "hour 20\n");
        helper.succeed();
    }
}
