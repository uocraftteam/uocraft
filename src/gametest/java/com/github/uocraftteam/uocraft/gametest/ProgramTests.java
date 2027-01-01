package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.block.custom.ServerBlockEntity;
import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest.Op;
import com.github.uocraftteam.uocraft.computer.ComputerServer;
import com.github.uocraftteam.uocraft.computer.ComputerState;
import com.github.uocraftteam.uocraft.computer.Limits;
import com.github.uocraftteam.uocraft.computer.Mailboxes;
import com.github.uocraftteam.uocraft.computer.User;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.List;

import static com.github.uocraftteam.uocraft.gametest.ClassroomSupport.*;
import static com.github.uocraftteam.uocraft.gametest.TestSupport.state;

/** Programs that run in real computers: scripts, redstone, messages between computers and between players. */
final class ProgramTests {
    private ProgramTests() {
    }

    static void addTests() {
        ModGameTests.add("program/redstone_is_real", ProgramTests::redstone);
        ModGameTests.add("program/computers_exchange_messages", ProgramTests::ports);
        ModGameTests.add("program/ssh_runs_commands_and_forwards_ctrl_c", ProgramTests::ssh);
        ModGameTests.add("program/example_scripts_work", ProgramTests::examples);
        ModGameTests.add("program/rc_local_runs_when_loaded", ProgramTests::loading);
        ModGameTests.add("program/terminals_belong_to_their_player", ProgramTests::terminals);
        ModGameTests.add("program/players_chat", ProgramTests::chat);
        ModGameTests.add("program/mail_waits_in_the_server", 500, ProgramTests::mail);
        ModGameTests.add("program/server_window", ProgramTests::server);
    }

    private static void contains(GameTestHelper helper, String text, String expected) {
        helper.assertTrue(text.contains(expected), "expected <" + expected + "> in <" + text + ">");
    }

    private static int output(GameTestHelper helper, BlockPos pos, String side) {
        ComputerBlockEntity computer = machine(helper, pos);
        return computer.redstoneOutput(computer.side(side));
    }

    private static boolean lit(GameTestHelper helper, BlockPos pos) {
        return state(helper, pos).getValue(RedstoneLampBlock.LIT);
    }

    /** The network of {@link ClassroomSupport}, with both computers named and owned by a player. */
    private static FakePlayer network(GameTestHelper helper) {
        wire(helper);
        FakePlayer player = user(helper, "ana");
        machine(helper, A).setOwner(player);
        machine(helper, B).setOwner(player);
        run(helper, player, A, "hostname alpha");
        run(helper, player, B, "hostname beta");
        return player;
    }

    private static void redstone(GameTestHelper helper) {
        // A computer faces north by default: behind it is south
        helper.setBlock(A, computer());
        helper.setBlock(A.south(), Blocks.REDSTONE_LAMP);
        FakePlayer player = user(helper, "ana");
        expect(helper, player, A, "redstone set back 15", "");
        helper.assertTrue(lit(helper, A.south()), "the lamp behind is on");
        helper.setBlock(A.east(), Blocks.REDSTONE_BLOCK);
        expect(helper, player, A, "redstone get left; redstone get right", "15\n0");
        expectContains(helper, player, A, "redstone set back 16", "the power goes from 0 to 15");
        expectContains(helper, player, A, "redstone get middle", "unknown side");

        // Only one change per side and tick: the second one waits for the next tick
        run(helper, player, A, "redstone set back 0; redstone set back 7");
        helper.runAfterDelay(4, () -> {
            helper.assertValueEqual(output(helper, A, "back"), 7, "output");
            helper.setBlock(A, Blocks.AIR);
        });
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(!lit(helper, A.south()), "the lamp goes off when the computer is broken");
            helper.succeed();
        });
    }

    private static void ports(GameTestHelper helper) {
        FakePlayer player = network(helper);
        expect(helper, player, A, "hosts", "alpha\nbeta");
        run(helper, player, B, "msg=$(recv 7); echo \"got $msg\"");
        helper.assertTrue(machine(helper, B).kernel().busy(terminal(helper, player, B)), "waiting for a message");
        expect(helper, player, A, "send beta 7 hello there", "");
        contains(helper, terminal(helper, player, B).screen(), "got hello there\n");

        run(helper, player, B, "send alpha 8 one; send all 8 two");
        expect(helper, player, A, "recv -s 8; recv -s 8", "beta: one\nbeta: two");
        expect(helper, player, A, "recv -t 0 8; echo $?", "1");
        expect(helper, player, A, "send gamma 1 x", "send: gamma: Name or service not known");
        expect(helper, player, A, "send beta 0 x", "send: 0: invalid port");
        expectContains(helper, player, A, "i=0; while send beta 9 x; do i=$((i+1)); done; echo $i", "Queue full\n" + Limits.MAX_QUEUE);

        run(helper, player, B, "recv 3");
        helper.setBlock(SERVER, Blocks.AIR);
        helper.runAfterDelay(4, () -> {
            contains(helper, terminal(helper, player, B).screen(), "recv: Network is unreachable");
            expect(helper, player, A, "send beta 1 x", "send: beta: Network is unreachable");
            helper.succeed();
        });
    }

    private static void ssh(GameTestHelper helper) {
        FakePlayer player = network(helper);
        expect(helper, player, A, "ssh beta hostname", "beta");
        expect(helper, player, A, "ssh beta 'echo $((2 + 2)); exit 3'; echo $?", "4\n3");
        expect(helper, player, A, "for h in $(hosts); do ssh $h 'echo $HOSTNAME > /tmp/id; cat /tmp/id'; done", "alpha\nbeta");
        helper.assertTrue(machine(helper, B).disk().isFile("/tmp/id"), "written on the other computer");
        expect(helper, player, A, "echo whoami | ssh beta | grep -c ana", "3");

        // Ctrl+C stops what runs on the other side, not the session
        run(helper, player, A, "ssh beta");
        run(helper, player, A, "while true; do sleep 1; done");
        String id = Integer.toString(terminal(helper, player, A).id());
        ask(helper, player, A, Op.INTERRUPT, id, "");
        expect(helper, player, A, "hostname", "beta");
        expectContains(helper, player, A, "ssh alpha", "Connected to alpha");
        expect(helper, player, A, "hostname", "alpha");
        run(helper, player, A, "exit");
        expect(helper, player, A, "hostname", "beta");

        // Closing the terminal leaves nothing behind
        ask(helper, player, A, Op.CLOSE_TERMINAL, id, "");
        pump(helper, A);
        helper.assertValueEqual(machine(helper, B).kernel().processes().size(), 1, "only the terminal that was open on beta");
        helper.succeed();
    }

    private static void examples(GameTestHelper helper) {
        FakePlayer player = network(helper);
        helper.setBlock(B.south(), Blocks.REDSTONE_LAMP);

        run(helper, player, B, "sh /usr/share/examples/switch.sh listen back");
        run(helper, player, A, "sh /usr/share/examples/switch.sh beta on");
        helper.assertTrue(lit(helper, B.south()), "switched on from the other computer");
        String onB = Integer.toString(terminal(helper, player, B).id());
        ask(helper, player, B, Op.INTERRUPT, onB, "");

        run(helper, player, B, "sh /usr/share/examples/chat.sh alpha");
        run(helper, player, A, "sh /usr/share/examples/chat.sh");
        run(helper, player, A, "hi beta");
        contains(helper, terminal(helper, player, B).screen(), "alpha: hi beta\n");
        run(helper, player, B, "hi yourself");
        contains(helper, terminal(helper, player, A).screen(), "beta: hi yourself\n");
        ask(helper, player, A, Op.END_INPUT, Integer.toString(terminal(helper, player, A).id()), "");
        pump(helper, A);
        helper.assertValueEqual(machine(helper, A).kernel().processes().size(), 1, "processes once the chat is left");

        ask(helper, player, B, Op.INTERRUPT, onB, "");
        run(helper, player, B, "sh /usr/share/examples/clock.sh");
        contains(helper, terminal(helper, player, B).screen(), "1  Day ");
        helper.runAfterDelay(14, () -> {
            helper.assertValueEqual(output(helper, B, "back"), 0, "half a second later the clock is off");
            helper.succeed();
        });
    }

    private static void loading(GameTestHelper helper) {
        FakePlayer player = network(helper);
        run(helper, player, A, "echo 'whoami > /tmp/up; ssh beta touch /tmp/from-alpha; redstone set top 9' > /etc/rc.local");
        var registries = helper.getLevel().registryAccess();
        ComputerBlockEntity old = machine(helper, A);
        ComputerBlockEntity loaded = new ComputerBlockEntity(old.getBlockPos(), old.getBlockState());
        loaded.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, registries, old.saveWithoutMetadata(registries)));
        helper.assertValueEqual(loaded.kernel().processes().size(), 0, "processes are not saved");

        // Putting the copy in the world is what loading a chunk does
        helper.getLevel().setBlockEntity(loaded);
        helper.runAfterDelay(6, () -> {
            expect(helper, player, A, "cat /tmp/up", "ana");
            helper.assertTrue(machine(helper, B).disk().isFile("/tmp/from-alpha"), "it works with the permissions of the owner");
            helper.assertValueEqual(output(helper, A, "top"), 9, "redstone");
            helper.succeed();
        });
    }

    private static void terminals(GameTestHelper helper) {
        wire(helper);
        FakePlayer owner = user(helper, "ana");
        FakePlayer other = user(helper, "luis");
        ComputerBlockEntity computer = machine(helper, A);
        computer.setOwner(owner);
        String id = Integer.toString(terminal(helper, owner, A).id());
        run(helper, owner, A, "echo private");
        run(helper, other, A, "pwd");

        ComputerState seen = ComputerState.of(computer, computer.lan(), User.of(other));
        helper.assertValueEqual(seen.terminals().size(), 1, "only their own terminal");
        helper.assertTrue(!seen.terminals().getFirst().screen().contains("private"), "not the one of the owner");
        helper.assertValueEqual(seen.processes().stream().filter(ComputerState.Process::killable).count(), 1L, "what the visitor may end");
        helper.assertValueEqual(ComputerState.of(computer, computer.lan(), User.of(owner)).processes().stream()
                .filter(ComputerState.Process::killable).count(), 2L, "what the owner may end");

        ask(helper, other, A, Op.INPUT, id, "touch /tmp/intruder");
        ask(helper, other, A, Op.CLOSE_TERMINAL, id, "");
        ask(helper, other, A, Op.KILL, Integer.toString(computer.kernel().processes().getFirst().pid), "");
        pump(helper, A);
        helper.assertTrue(!computer.disk().exists("/tmp/intruder"), "typing in the terminal of another player");
        helper.assertValueEqual(computer.kernel().terminals(User.of(owner)).size(), 1, "closing the terminal of another player");

        var buffer = Unpooled.buffer();
        ComputerState.STREAM_CODEC.encode(buffer, seen);
        helper.assertValueEqual(ComputerState.STREAM_CODEC.decode(buffer), seen, "state through the wire");
        helper.assertValueEqual(buffer.readableBytes(), 0, "nothing left over");
        buffer.release();
        helper.succeed();
    }

    private static String say(GameTestHelper helper, FakePlayer player, BlockPos pos, Op op, String to, String text) {
        ComputerReply reply = ask(helper, player, pos, op, to, text);
        helper.assertValueEqual(reply.kind(), ComputerReply.Kind.SENT, "kind of reply");
        return reply.error();
    }

    private static void chat(GameTestHelper helper) {
        FakePlayer ana = network(helper);
        FakePlayer luis = user(helper, "Luis");
        ComputerServer.open(ana, helper.absolutePos(A));
        helper.assertValueEqual(say(helper, ana, A, Op.SAY, "luis", "hi"), "not_here", "nobody there");
        ComputerServer.open(luis, helper.absolutePos(B));
        expect(helper, ana, A, "who", "ana              alpha\nLuis             beta");
        expect(helper, luis, B, "write ghost hello", "write: ghost: not logged in");
        helper.assertValueEqual(say(helper, ana, A, Op.SAY, "luis", "hi"), "", "names ignore case");
        helper.assertValueEqual(say(helper, ana, A, Op.SAY, "", "again"), "too_fast", "one after another");
        helper.assertValueEqual(say(helper, luis, B, Op.SAY, "", "hi all"), "", "to everybody");
        helper.assertValueEqual(say(helper, ana, A, Op.SAY, "", "  "), "empty_message", "empty");

        ask(helper, luis, B, Op.CLOSE, "", "");
        helper.assertValueEqual(say(helper, ana, A, Op.SAY, "luis", "bye"), "not_here", "closed the computer");
        helper.setBlock(SERVER, Blocks.AIR);
        helper.assertValueEqual(say(helper, ana, A, Op.SAY, "", "alone"), "no_network", "without server");
        helper.succeed();
    }

    private static ServerBlockEntity serverEntity(GameTestHelper helper) {
        return (ServerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(SERVER));
    }

    private static void mail(GameTestHelper helper) {
        FakePlayer ana = network(helper);
        FakePlayer luis = user(helper, "Luis");
        helper.assertValueEqual(say(helper, ana, A, Op.MAIL, "luis", "hi"), "no_user", "never used this network");
        ComputerServer.open(luis, helper.absolutePos(B));
        ask(helper, luis, B, Op.CLOSE, "", "");
        helper.assertValueEqual(say(helper, ana, A, Op.MAIL, "luis", "see\nyou\tthere"), "", "sent to who is away");

        ComputerReply box = ask(helper, luis, B, Op.READ_MAIL, "", "");
        helper.assertValueEqual(box.lines().size(), 1, "mails");
        String[] parts = box.lines().getFirst().split("\t");
        helper.assertTrue(parts.length == 3 && parts[0].equals("ana") && parts[2].equals("see you    there"), "mail: " + box.lines());
        helper.assertValueEqual(ask(helper, ana, A, Op.READ_MAIL, "", "").lines().size(), 0, "not in the mailbox of the sender");
        expectContains(helper, luis, A, "mail", "From ana  Day ");

        var registries = helper.getLevel().registryAccess();
        ServerBlockEntity server = serverEntity(helper);
        ServerBlockEntity loaded = new ServerBlockEntity(server.getBlockPos(), server.getBlockState());
        loaded.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, registries, server.saveWithoutMetadata(registries)));
        helper.assertValueEqual(loaded.mailboxes().mail(User.of(luis)), server.mailboxes().mail(User.of(luis)), "saved mail");

        helper.runAfterDelay(12, () -> {
            expect(helper, ana, A, "echo from a pipe | mail Luis", "");
            expectContains(helper, luis, B, "mail", "  from a pipe");
            expect(helper, luis, B, "mail -d; mail", "No mail for Luis");
        });
        helper.runAfterDelay(14, () -> {
            // A script cannot flood anybody: it waits between mails, and stops when the mailbox is full
            run(helper, ana, A, "while mail luis spam; do :; done");
            helper.assertTrue(serverEntity(helper).mailboxes().mail(User.of(luis)).size() <= 1, "one at a time");
        });
        helper.runAfterDelay(20 + 11 * (Mailboxes.MAX_MAILS + 2), () -> {
            contains(helper, terminal(helper, ana, A).screen(), "mail: luis: Mailbox full");
            helper.assertValueEqual(serverEntity(helper).mailboxes().mail(User.of(luis)).size(), Mailboxes.MAX_MAILS, "mails");
            helper.succeed();
        });
    }

    private static void server(GameTestHelper helper) {
        FakePlayer ana = network(helper);
        ComputerServer.open(ana, helper.absolutePos(A));
        List<String> lines = ask(helper, ana, A, Op.SERVER, "", "").lines();
        helper.assertValueEqual(lines, List.of("server\t10.0.0.1", "blocks\t5\t512", "computers\t2\t253", "mail\t0\t32",
                "user\tana\talpha"), "server");
        helper.setBlock(SERVER, Blocks.AIR);
        helper.assertValueEqual(ask(helper, ana, A, Op.SERVER, "", "").error(), "no_network", "without server");
        helper.succeed();
    }
}
