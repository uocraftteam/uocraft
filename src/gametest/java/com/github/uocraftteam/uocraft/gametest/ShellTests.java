package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.computer.Limits;
import com.github.uocraftteam.uocraft.computer.Machine;
import com.github.uocraftteam.uocraft.computer.ShellError;
import com.github.uocraftteam.uocraft.computer.User;
import com.github.uocraftteam.uocraft.computer.UserFiles;
import com.github.uocraftteam.uocraft.computer.VirtualFileSystem;
import com.github.uocraftteam.uocraft.computer.kernel.Kernel;
import com.github.uocraftteam.uocraft.computer.kernel.Terminal;
import net.minecraft.gametest.framework.GameTestHelper;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/** The interpreter and the process table, on their own: no blocks, the clock is moved by hand. */
final class ShellTests {
    private static final User USER = new User(new UUID(0, 1), "ana", false);
    private static final User VISITOR = new User(new UUID(0, 2), "luis", false);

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
        ModGameTests.add("shell/players_do_not_share_terminals", ShellTests::users);
        ModGameTests.add("shell/rc_local_runs_at_boot", ShellTests::boot);
    }

    /** A computer with no world around it. */
    private static final class Pc implements Machine {
        long time;
        final VirtualFileSystem disk = new VirtualFileSystem();
        final UserFiles files = new UserFiles(this, USER);
        final Kernel kernel = new Kernel(this);
        final Terminal terminal;
        int[] redstone = new int[6];
        private int mostWork;

        Pc() {
            for (String directory : List.of(UserFiles.HOME, "/etc", "/tmp")) {
                files.mkdir(directory, true);
            }
            files.write("/etc/rc.local", "");
            terminal = kernel.openTerminal(USER);
        }

        void tick(int ticks) {
            for (int i = 0; i < ticks; i++) {
                time++;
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
        public VirtualFileSystem disk() {
            return disk;
        }

        @Override
        public void diskChanged() {
        }

        @Override
        public boolean isAdmin(User user) {
            return user.is(USER);
        }

        @Override
        public User systemUser() {
            return USER;
        }

        @Override
        public boolean isWatching(User user) {
            return false;
        }

        @Override
        public boolean online() {
            return false;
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

    private static void check(GameTestHelper helper, Pc machine, String script, String expected) {
        String output = machine.script(script);
        helper.assertTrue(output.equals(expected),
                "script <" + script + "> printed <" + output + "> instead of <" + expected + ">");
    }

    private static void contains(GameTestHelper helper, String text, String expected) {
        helper.assertTrue(text.contains(expected), "expected <" + expected + "> in <" + text + ">");
    }

    private static void expansions(GameTestHelper helper) {
        Pc pc = new Pc();
        check(helper, pc, "a=world; echo hello $a \"$a  x\" '$a' \\$a ${a}s", "hello world world  x $a $a worlds\n");
        check(helper, pc, "a='1   2'; echo $a; echo \"$a\"", "1 2\n1   2\n");
        check(helper, pc, "echo $((2 + 3 * 4)) $(( (2+3)*4 )) $((7 % 4)) $((-3 + 1))", "14 20 3 -2\n");
        check(helper, pc, "n=5; n=$((n + 1)); echo $n $(($n > 3 && n < 10))", "6 1\n");
        check(helper, pc, "x=$(echo a; echo b); echo \"$x\"; echo $(echo $(echo deep))", "a\nb\ndeep\n");
        check(helper, pc, "false; echo $?; true; echo $?; nothing; echo $?", "1\n0\nsh: nothing: command not found\n127\n");
        check(helper, pc, "echo ${missing:-fallback} \"${missing}\" end", "fallback  end\n");
        check(helper, pc, "cd /usr/share/examples; echo *.sh; echo '*.sh' nothing*", "chat.sh clock.sh switch.sh\n*.sh nothing*\n");
        check(helper, pc, "echo ~ ~/x # a comment", "/home/user /home/user/x\n");
        check(helper, pc, "v=$(cd /tmp; pwd); echo $v; pwd", "/tmp\n/home/user\n");
        helper.succeed();
    }

    private static void controlFlow(GameTestHelper helper) {
        Pc pc = new Pc();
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
        Pc pc = new Pc();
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
        Pc pc = new Pc();
        pc.type("mkdir -p a/b; cd a; touch b/f; cp b/f g; mv g h; cd ~");
        check(helper, pc, "cd a; ls | cat; ls b; pwd; cd ..; pwd", "b\nh\nf\n/home/user/a\n/home/user\n");
        contains(helper, pc.type("cd /nowhere"), "cd: /nowhere: No such file or directory");
        contains(helper, pc.type("cat /tmp"), "cat: /tmp: Is a directory");
        contains(helper, pc.type("rm /home/user/a"), "rm: cannot remove '/home/user/a': Is a directory");
        contains(helper, pc.type("mkdir /tmp"), "mkdir: cannot create directory '/tmp': File exists");
        contains(helper, pc.type("echo x > /usr/x"), "sh: /usr/x: Read-only file system");
        contains(helper, pc.type("rm -r /home/user/a; ls /home/user/a"), "ls: cannot access '/home/user/a': No such file or directory");
        contains(helper, pc.type("cd ~; pwd"), "\n/home/user\n");
        helper.assertTrue(pc.kernel.history(USER).contains("cd ~; pwd"), "history");
        contains(helper, pc.type("whoami; hostname"), "ana\npc-test\n");
        contains(helper, pc.type("send other 1 hi"), "send: Network is unreachable");
        contains(helper, pc.type("recv 1"), "recv: Network is unreachable");
        helper.succeed();
    }

    private static void scripts(GameTestHelper helper) {
        Pc pc = new Pc();
        pc.files.write("/home/user/args.sh", "#!/bin/sh\necho $# $1 \"$2\"\nfor a in \"$@\"; do echo \"($a)\"; done\nshift\necho $1\nexit 7\n");
        check(helper, pc, "./args.sh one 'two words'; echo $?", "2 one two words\n(one)\n(two words)\ntwo words\n7\n");
        check(helper, pc, "x=1; export y=2; echo 'echo \"$x-$y\"' > env.sh; sh env.sh; . ./env.sh", "-2\n1-2\n");
        check(helper, pc, "sh none.sh", "sh: none.sh: No such file or directory\n");
        helper.succeed();
    }

    private static void suspend(GameTestHelper helper) {
        Pc pc = new Pc();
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
        Pc pc = new Pc();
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
        Pc pc = new Pc();
        contains(helper, pc.type("sleep 100 &"), "[1] 101\n");
        contains(helper, pc.type("jobs"), "[1]  101 Running  sleep 100 &");
        contains(helper, pc.type("ps"), "  101   100   1 ana              sleep 100");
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
        Pc pc = new Pc();
        contains(helper, pc.script("a=x; while true; do a=$a$a; done"), "out of memory");
        contains(helper, pc.script("while true; do echo 0123456789012345678901234567890123456789 >> big; done"), "File too large");
        helper.assertTrue(pc.files.read("/home/user/big").length() <= Limits.MAX_FILE_SIZE, "file size");
        contains(helper, pc.script("i=0; while true; do i=$((i+1)); echo > n$i || exit 1; done"), "No space left on device");
        helper.assertTrue(pc.disk.nodeCount() <= VirtualFileSystem.MAX_NODES, "number of files: " + pc.disk.nodeCount());

        pc = new Pc();
        pc.files.write("/tmp/bomb.sh", "sh /tmp/bomb.sh & sh /tmp/bomb.sh\n");
        pc.type("sh /tmp/bomb.sh");
        helper.assertTrue(pc.kernel.processes().size() <= Limits.MAX_PROCESSES, "process table");
        // A table full of processes does not stop a reboot
        pc.kernel.boot();
        helper.assertValueEqual(pc.kernel.processes().size(), 0, "processes after a reboot");

        pc = new Pc();
        contains(helper, pc.script("echo $(seq 100000)"), "too large");
        contains(helper, pc.script("echo " + "$(".repeat(200) + ")".repeat(200)), "nesting too deep");
        contains(helper, pc.script("(".repeat(500)), "nesting too deep");
        contains(helper, pc.script("echo $((" + "-".repeat(500) + "1))"), "too deep");
        contains(helper, pc.script("echo $((1/0))"), "division by zero");
        helper.succeed();
    }

    private static void syntax(GameTestHelper helper) {
        Pc pc = new Pc();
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

    private static void users(GameTestHelper helper) {
        Pc pc = new Pc();
        pc.type("sleep 100 &");
        Terminal other = pc.kernel.openTerminal(VISITOR);
        pc.tick(2);
        helper.assertValueEqual(pc.kernel.terminals(VISITOR), List.of(other), "terminals of the visitor");
        helper.assertValueEqual(pc.kernel.terminals(USER), List.of(pc.terminal), "terminals of the owner");
        pc.kernel.type(other.id(), "whoami; kill 101; reboot; echo x > /etc/rc.local; ls > mine; cat mine");
        pc.tick(5);
        contains(helper, other.screen(), "luis\nkill: (101) - Operation not permitted\nreboot: Permission denied\n"
                + "sh: /etc/rc.local: Permission denied\nmine\n");
        helper.assertTrue(pc.kernel.process(101) != null, "the process of the owner goes on");
        contains(helper, pc.type("cat mine; kill %1"), "mine\n");
        helper.assertTrue(pc.kernel.history(VISITOR).size() == 1 && !pc.kernel.history(USER).contains("whoami"), "history");

        for (int i = 1; i < Limits.MAX_TERMINALS; i++) {
            pc.kernel.openTerminal(VISITOR);
        }
        try {
            pc.kernel.openTerminal(VISITOR);
            helper.fail("too many terminals");
        } catch (ShellError e) {
            helper.assertValueEqual(e.getMessage(), "Too many terminals", "limit");
        }
        helper.succeed();
    }

    private static void boot(GameTestHelper helper) {
        Pc pc = new Pc();
        pc.files.write("/etc/rc.local", "echo booted\nwhile true; do sleep 1; done\n");
        pc.kernel.boot();
        pc.tick(5);
        helper.assertValueEqual(pc.kernel.terminals().size(), 0, "terminals after a reboot");
        helper.assertValueEqual(pc.kernel.processes().size(), 1, "the service");
        helper.assertValueEqual(pc.files.read(Kernel.BOOT_LOG), "booted\n", "boot log");
        helper.succeed();
    }
}
