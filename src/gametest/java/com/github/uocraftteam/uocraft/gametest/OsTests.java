package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.block.custom.ModDataComponents;
import com.github.uocraftteam.uocraft.block.custom.ServerBlockEntity;
import com.github.uocraftteam.uocraft.block.custom.TableBlock;
import com.github.uocraftteam.uocraft.os.DiskData;
import com.github.uocraftteam.uocraft.os.OsException;
import com.github.uocraftteam.uocraft.os.OsLimits;
import com.github.uocraftteam.uocraft.os.OsReplyPayload;
import com.github.uocraftteam.uocraft.os.OsRequestPayload;
import com.github.uocraftteam.uocraft.os.OsSessions;
import com.github.uocraftteam.uocraft.os.ServerSystem;
import com.github.uocraftteam.uocraft.os.Shell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.github.uocraftteam.uocraft.gametest.TestSupport.*;

/** The operating system: the shell on its own, and computers talking to a server block. */
final class OsTests {
    private OsTests() {
    }

    static void addTests() {
        ModGameTests.add("os/shell_handles_files", OsTests::files);
        ModGameTests.add("os/shell_has_pipes_and_redirections", OsTests::pipes);
        ModGameTests.add("os/shell_enforces_permissions", OsTests::permissions);
        ModGameTests.add("os/shell_enforces_limits", OsTests::limits);
        ModGameTests.add("os/two_computers_share_a_server", OsTests::shared);
        ModGameTests.add("os/users_talk_to_each_other", OsTests::talk);
        ModGameTests.add("os/no_network_without_server", OsTests::noNetwork);
        ModGameTests.add("os/requests_are_checked", OsTests::checked);
        ModGameTests.add("os/disk_is_saved_with_the_world", OsTests::saved);
        ModGameTests.add("os/disk_travels_with_the_server_item", OsTests::travels);
        ModGameTests.add("os/bench_agrees_on_one_server", OsTests::bench);
    }

    // ---- the shell ----

    /** A server system with alice, its administrator, and bob. */
    private static final class Machine implements Shell.Network {
        final ServerSystem system = new ServerSystem();
        String cwd = "";
        String user = "";

        Machine(GameTestHelper helper) {
            try {
                system.login(UUID.randomUUID(), "Alice", "eii-test");
                system.login(UUID.randomUUID(), "Bob", "eii-test");
            } catch (OsException e) {
                helper.fail(e.getMessage());
            }
            as("alice");
        }

        Machine as(String name) {
            user = name;
            cwd = ServerSystem.home(name);
            return this;
        }

        String run(String line) {
            Shell.Result result = new Shell(system, this, user, cwd, 0).run(line);
            cwd = result.cwd();
            return result.output();
        }

        @Override
        public String hostname() {
            return "eii-test";
        }

        @Override
        public List<String> who() {
            return List.of();
        }

        @Override
        public boolean write(String from, String to, String text) {
            return false;
        }

        @Override
        public void wall(String from, String text) {
        }

        @Override
        public void mailArrived(String from, String to) {
        }
    }

    private static void expect(GameTestHelper helper, Machine machine, String command, String output) {
        String got = machine.run(command);
        helper.assertTrue(got.equals(output), "'" + command + "' printed '" + got + "' instead of '" + output + "'");
    }

    private static void files(GameTestHelper helper) {
        Machine m = new Machine(helper);
        expect(helper, m, "pwd", "/home/alice\n");
        expect(helper, m, "whoami", "alice\n");
        expect(helper, m, "hostname", "eii-test\n");
        expect(helper, m, "ls", "");
        expect(helper, m, "mkdir -p apuntes/so", "");
        expect(helper, m, "cd apuntes/so", "");
        expect(helper, m, "pwd", "/home/alice/apuntes/so\n");
        expect(helper, m, "touch a.txt b.txt", "");
        expect(helper, m, "ls", "a.txt  b.txt\n");
        expect(helper, m, "echo 'hola   mundo' > ../so/a.txt", "");
        expect(helper, m, "cat a.txt", "hola   mundo\n");
        expect(helper, m, "cp a.txt ~/copia", "");
        expect(helper, m, "mv b.txt c.txt", "");
        expect(helper, m, "ls /home/alice/apuntes/so", "a.txt  c.txt\n");
        expect(helper, m, "rm *.txt", "");
        expect(helper, m, "ls", "");
        expect(helper, m, "cd ~", "");
        expect(helper, m, "cat copia", "hola   mundo\n");
        expect(helper, m, "rm apuntes", "rm: cannot remove 'apuntes': Is a directory\n");
        expect(helper, m, "cp apuntes x", "cp: cannot copy 'apuntes': Omitting directory\n");
        expect(helper, m, "cp -r apuntes apuntes/so/x", "cp: cannot copy 'apuntes': Cannot copy a directory into itself\n");
        expect(helper, m, "mv apuntes apuntes/so", "mv: cannot move 'apuntes': Cannot move a directory into itself\n");
        expect(helper, m, "cp -r apuntes otros", "");
        expect(helper, m, "rm -r apuntes otros", "");
        expect(helper, m, "ls", "copia\n");
        expect(helper, m, "cat nada", "cat: nada: No such file or directory\n");
        expect(helper, m, "cd copia", "cd: copia: Not a directory\n");
        expect(helper, m, "mkdir /home", "mkdir: cannot create directory '/home': File exists\n");
        expect(helper, m, "vim", "vim: command not found\n");
        expect(helper, m, "echo \"abc", "sh: syntax error: unterminated quoted string\n");
        helper.succeed();
    }

    private static void pipes(GameTestHelper helper) {
        Machine m = new Machine(helper);
        expect(helper, m, "echo uno > f", "");
        expect(helper, m, "echo dos >> f", "");
        expect(helper, m, "echo tres>>f", "");
        expect(helper, m, "cat f", "uno\ndos\ntres\n");
        expect(helper, m, "cat f | grep o", "uno\ndos\n");
        expect(helper, m, "cat f | grep -v o | wc -l", "1\n");
        expect(helper, m, "grep -n dos f", "2:dos\n");
        expect(helper, m, "grep -ic UNO f", "1\n");
        expect(helper, m, "head -n 1 f", "uno\n");
        expect(helper, m, "cat f | head -2 | tail -1", "dos\n");
        expect(helper, m, "wc f", "3 3 13 f\n");
        expect(helper, m, "ls | grep f > g", "");
        expect(helper, m, "cat g", "f\n");
        expect(helper, m, "echo 'a | b > c'", "a | b > c\n");
        expect(helper, m, "cat nada | wc -l", "cat: nada: No such file or directory\n0\n");
        expect(helper, m, "| wc", "sh: syntax error near '|'\n");
        expect(helper, m, "echo >", "sh: syntax error near '>'\n");
        helper.succeed();
    }

    private static void permissions(GameTestHelper helper) {
        Machine m = new Machine(helper);
        expect(helper, m, "echo secreto > nota", "");
        helper.assertTrue(m.run("ls -l").contains("-rw-r--r-- alice"), "ls -l shows mode and owner");
        m.as("bob");
        expect(helper, m, "cat /home/alice/nota", "secreto\n");
        expect(helper, m, "echo x >> /home/alice/nota", "sh: /home/alice/nota: Permission denied\n");
        expect(helper, m, "rm /home/alice/nota", "rm: cannot remove '/home/alice/nota': Permission denied\n");
        expect(helper, m, "sudo cat /home/alice/nota", "bob is not in the sudoers file.\n");
        expect(helper, m, "chmod 777 /home/alice/nota", "chmod: cannot change '/home/alice/nota': Operation not permitted\n");
        expect(helper, m, "echo de-bob > /srv/compartido/bob", "");
        m.as("alice");
        expect(helper, m, "chmod go-rwx ~", "");
        helper.assertTrue(m.run("ls -l /home").contains("drwx------ alice"), "chmod go-rwx");
        m.as("bob");
        expect(helper, m, "cat /home/alice/nota", "cat: /home/alice/nota: Permission denied\n");
        expect(helper, m, "ls /home/alice", "ls: cannot access '/home/alice': Permission denied\n");
        // The sticky bit keeps others from deleting in the shared folder
        m.as("alice");
        expect(helper, m, "echo de-alice > /srv/compartido/alice", "");
        m.as("bob");
        expect(helper, m, "rm /srv/compartido/alice", "rm: cannot remove '/srv/compartido/alice': Operation not permitted\n");
        expect(helper, m, "rm /srv/compartido/bob", "");
        // The administrator has sudo, but redirections are still theirs
        m.as("alice");
        expect(helper, m, "sudo whoami", "root\n");
        expect(helper, m, "echo hi > /etc/motd", "sh: /etc/motd: Permission denied\n");
        expect(helper, m, "echo hi | sudo tee /etc/motd", "hi\n");
        expect(helper, m, "cat /etc/motd", "hi\n");
        expect(helper, m, "chown bob nota", "chown: changing ownership of 'nota': Operation not permitted\n");
        expect(helper, m, "sudo chown bob nota", "");
        helper.assertTrue(m.run("ls -l nota").contains(" bob "), "bob owns it now");
        expect(helper, m, "sudo rm -r /", "rm: cannot remove '/': Permission denied\n");
        helper.succeed();
    }

    private static void limits(GameTestHelper helper) {
        Machine m = new Machine(helper);
        expect(helper, m, "echo " + "a".repeat(OsLimits.MAX_COMMAND), "sh: line too long\n");
        expect(helper, m, "echo " + "a".repeat(200) + " > big", "");
        for (int i = 0; i < 5; i++) {
            m.run("cat big big > big2");
            m.run("cat big2 big2 > big");
        }
        helper.assertTrue(m.run("cat big2 big2 > huge").contains("File too large"), "one file is bounded");
        for (int i = 0; i < 20; i++) {
            m.run("cp big copy" + i);
        }
        helper.assertTrue(m.system.files().usedChars() <= OsLimits.MAX_TOTAL_CHARS, "the disk is bounded");
        helper.assertTrue(m.run("cp big one_more").contains("No space left on device"), "and says so");
        expect(helper, m, "rm copy* big big2", "");
        for (int i = 0; i < OsLimits.MAX_NODES; i++) {
            m.run("touch n" + i);
        }
        helper.assertValueEqual(m.system.files().count(), OsLimits.MAX_NODES, "files");
        expect(helper, m, "touch x", "touch: cannot touch 'x': No space left on device\n");
        expect(helper, m, "mkdir " + "d".repeat(OsLimits.MAX_NAME + 1),
                "mkdir: cannot create directory '" + "d".repeat(OsLimits.MAX_NAME + 1) + "': File name too long\n");
        helper.assertTrue(m.run("ls -l").lines().count() <= OsLimits.MAX_OUTPUT_LINES + 1, "output is bounded");
        helper.succeed();
    }

    // ---- computers and server ----

    /** A player at a computer, keeping what the server answers. */
    private static final class Terminal {
        final GameTestHelper helper;
        final FakePlayer player;
        final BlockPos computer;
        final List<OsReplyPayload> replies = new ArrayList<>();

        Terminal(GameTestHelper helper, BlockPos computer) {
            this.helper = helper;
            this.player = TestSupport.player(helper, GameType.SURVIVAL);
            this.computer = helper.absolutePos(computer);
            player.setPos(this.computer.getX() + 0.5, this.computer.getY(), this.computer.getZ() + 1.5);
            OsSessions.open(player, this.computer, replies::add);
            send(OsRequestPayload.HELLO, "", "", 0);
        }

        void send(int op, String target, String data, long number) {
            OsSessions.handle(player, new OsRequestPayload(computer, op, target, data, number));
        }

        OsReplyPayload last(int kind) {
            for (int i = replies.size() - 1; i >= 0; i--) {
                if (replies.get(i).kind() == kind) {
                    return replies.get(i);
                }
            }
            helper.fail("no reply of kind " + kind + " in " + replies);
            return null;
        }

        String exec(String command) {
            send(OsRequestPayload.EXEC, "", command, 0);
            return last(OsReplyPayload.TERM).data();
        }

        String user() {
            return last(OsReplyPayload.HELLO).target().split("\n")[0];
        }
    }

    private static void computer(GameTestHelper helper, BlockPos pos, Direction facing) {
        helper.setBlock(pos, ModBlocks.COMPUTER.get().defaultBlockState()
                .setValue(ComputerBlock.FACING, facing)
                .setValue(ComputerBlock.KEYBOARD, true)
                .setValue(ComputerBlock.MOUSE, true)
                .setValue(ComputerBlock.MONITOR, true));
    }

    /** Two computers with a server at {@link TestSupport#POS} behind both. */
    private static void room(GameTestHelper helper) {
        computer(helper, POS.south(), Direction.SOUTH);
        computer(helper, POS.east(), Direction.EAST);
        helper.setBlock(POS, ModBlocks.SERVER_BLOCK.get());
    }

    private static ServerBlockEntity serverAt(GameTestHelper helper, BlockPos pos) {
        return (ServerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    private static void shared(GameTestHelper helper) {
        room(helper);
        Terminal a = new Terminal(helper, POS.south());
        Terminal b = new Terminal(helper, POS.east());
        helper.assertTrue(!a.user().equals(b.user()), "two accounts: " + a.user() + " and " + b.user());

        a.exec("echo desde-a > /srv/compartido/nota");
        OsSessions.flush();
        b.replies.clear();
        a.exec("echo mas >> /srv/compartido/nota");
        OsSessions.flush();
        b.last(OsReplyPayload.CHANGED);
        helper.assertValueEqual(b.exec("cat /srv/compartido/nota"), "desde-a\nmas\n", "file seen from the other computer");

        b.send(OsRequestPayload.LIST, "/srv/compartido", "", 0);
        helper.assertTrue(b.last(OsReplyPayload.LIST).data().contains("\tnota"), "listed");

        // Editor: a stale save is refused, then forced
        String shared = "/srv/compartido/nota";
        a.send(OsRequestPayload.READ, shared, "", 0);
        long revision = a.last(OsReplyPayload.FILE).number() >> 1;
        a.exec("echo cambiado >> " + shared);
        a.send(OsRequestPayload.SAVE, shared, "viejo\n", revision);
        a.last(OsReplyPayload.CONFLICT);
        helper.assertTrue(a.exec("cat " + shared).contains("cambiado"), "not overwritten");
        a.send(OsRequestPayload.SAVE, shared, "nuevo\n", -1);
        a.last(OsReplyPayload.SAVED);
        helper.assertValueEqual(b.exec("cat " + shared), "nuevo\n", "overwritten on request");
        // And someone else's file cannot be saved over
        b.send(OsRequestPayload.SAVE, shared, "de b", -1);
        helper.assertValueEqual(b.last(OsReplyPayload.FILE_ERROR).data(), "Permission denied", "error");
        helper.succeed();
    }

    private static void talk(GameTestHelper helper) {
        room(helper);
        Terminal a = new Terminal(helper, POS.south());
        Terminal b = new Terminal(helper, POS.east());
        String who = a.exec("who");
        helper.assertTrue(who.contains(a.user()) && who.contains(b.user()) && who.lines().count() == 2, "who: " + who);

        helper.assertValueEqual(a.exec("write " + b.user() + " hola que tal"), "", "written");
        OsReplyPayload notice = b.last(OsReplyPayload.NOTICE);
        helper.assertValueEqual(notice.data(), "hola que tal", "message");
        helper.assertValueEqual(notice.target(), a.user(), "sender");

        b.send(OsRequestPayload.SAY, "", "a todos", 0);
        helper.assertValueEqual(a.last(OsReplyPayload.NOTICE).data(), "a todos", "wall");

        a.exec("echo nos vemos | mail " + b.user());
        helper.assertValueEqual((int) b.last(OsReplyPayload.NOTICE).number(), OsReplyPayload.NEW_MAIL, "mail notice");
        helper.assertTrue(b.exec("mail").contains("nos vemos"), "mail read");
        helper.assertTrue(a.exec("cat /var/mail/" + b.user()).contains("Permission denied"), "mail is private");

        OsSessions.close(b.player);
        helper.assertValueEqual(a.exec("write " + b.user() + " hola"),
                "write: " + b.user() + " is not logged in\n", "logged out");
        helper.assertValueEqual((int) a.exec("who").lines().count(), 1, "one left");
        helper.succeed();
    }

    private static void noNetwork(GameTestHelper helper) {
        computer(helper, POS.south(), Direction.SOUTH);
        Terminal a = new Terminal(helper, POS.south());
        a.last(OsReplyPayload.OFFLINE);
        a.send(OsRequestPayload.EXEC, "", "who", 0);
        helper.assertTrue(a.replies.stream().noneMatch(r -> r.kind() == OsReplyPayload.TERM), "nothing runs");

        helper.setBlock(POS, ModBlocks.SERVER_BLOCK.get());
        a.send(OsRequestPayload.HELLO, "", "", 0);
        a.exec("touch x");
        helper.setBlock(POS, Blocks.AIR);
        a.replies.clear();
        a.send(OsRequestPayload.EXEC, "", "ls", 0);
        a.last(OsReplyPayload.OFFLINE);
        helper.assertTrue(a.replies.stream().noneMatch(r -> r.kind() == OsReplyPayload.TERM), "server gone");
        helper.succeed();
    }

    private static void checked(GameTestHelper helper) {
        room(helper);
        Terminal a = new Terminal(helper, POS.south());

        // A position that is not the computer they opened is ignored
        a.replies.clear();
        OsSessions.handle(a.player, new OsRequestPayload(a.computer.above(), OsRequestPayload.EXEC, "", "ls", 0));
        helper.assertTrue(a.replies.isEmpty(), "ignored");

        // Walking away ends the session
        a.player.setPos(a.computer.getX() + 40, a.computer.getY(), a.computer.getZ());
        a.send(OsRequestPayload.EXEC, "", "ls", 0);
        a.last(OsReplyPayload.OFFLINE);
        a.replies.clear();
        a.player.setPos(a.computer.getX() + 0.5, a.computer.getY(), a.computer.getZ() + 1.5);
        a.send(OsRequestPayload.EXEC, "", "ls", 0);
        helper.assertTrue(a.replies.isEmpty(), "session closed");

        // So does taking the computer apart
        Terminal b = new Terminal(helper, POS.east());
        helper.setBlock(POS.east(), ModBlocks.COMPUTER.get());
        b.replies.clear();
        b.send(OsRequestPayload.EXEC, "", "ls", 0);
        b.last(OsReplyPayload.OFFLINE);

        // And requests are rate limited
        computer(helper, POS.south(), Direction.SOUTH);
        helper.setBlock(POS, Blocks.AIR);
        helper.setBlock(POS, ModBlocks.SERVER_BLOCK.get());
        Terminal c = new Terminal(helper, POS.south());
        c.replies.clear();
        for (int i = 0; i < OsLimits.MAX_REQUESTS_PER_SECOND * 2; i++) {
            c.send(OsRequestPayload.EXEC, "", "pwd", 0);
        }
        helper.assertTrue(c.replies.size() < OsLimits.MAX_REQUESTS_PER_SECOND, "limited: " + c.replies.size());
        OsSessions.close(c.player);
        helper.succeed();
    }

    private static void saved(GameTestHelper helper) {
        room(helper);
        Terminal a = new Terminal(helper, POS.south());
        a.exec("echo guardado > nota");
        a.exec("chmod 600 nota");

        ServerBlockEntity server = serverAt(helper, POS);
        var registries = helper.getLevel().registryAccess();
        var tag = server.saveWithFullMetadata(registries);
        BlockEntity loaded = BlockEntity.loadStatic(server.getBlockPos(), server.getBlockState(), tag, registries);
        ServerSystem system = ((ServerBlockEntity) loaded).system();
        ServerSystem before = server.system();

        helper.assertTrue(system.save().equals(before.save()), "the same disk");
        helper.assertTrue(system.admin().equals(a.player.getUUID()), "same administrator");
        try {
            helper.assertValueEqual(system.files().read(a.user(), "/home/" + a.user() + "/nota"), "guardado\n", "content");
            helper.assertValueEqual(system.files().get(a.user(), "/home/" + a.user() + "/nota").mode(), 0600, "mode");
        } catch (OsException e) {
            helper.fail(e.getMessage());
        }
        var encoded = DiskData.CODEC.encodeStart(NbtOps.INSTANCE, before.save()).getOrThrow();
        helper.assertTrue(DiskData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow().equals(before.save()), "codec");
        helper.succeed();
    }

    private static ItemStack droppedServer(GameTestHelper helper) {
        return helper.getLevel()
                .getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(POS)).inflate(4))
                .stream()
                .map(ItemEntity::getItem)
                .filter(stack -> stack.is(ModBlocks.SERVER_BLOCK.get().asItem()))
                .findFirst()
                .orElse(ItemStack.EMPTY);
    }

    private static void travels(GameTestHelper helper) {
        for (GameType gameType : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
            FakePlayer owner = player(helper, gameType);
            hold(owner, new ItemStack(ModBlocks.SERVER_BLOCK.get()));
            placeHeld(helper, owner);
            ServerBlockEntity server = serverAt(helper, POS);
            helper.assertTrue(owner.getUUID().equals(server.system().admin()), "who places it administers it");
            try {
                server.system().login(owner.getUUID(), "owner", "eii-test");
                server.system().files().write("owner", "/home/owner/nota", "viaja", false);
            } catch (OsException e) {
                helper.fail(e.getMessage());
            }

            breakBlock(helper, owner, POS);
            ItemStack item = droppedServer(helper);
            helper.assertTrue(item.has(ModDataComponents.DISK.get()), "disk on the item in " + gameType);
            helper.assertValueEqual(item.getCount(), 1, "one server");
            clearDrops(helper);

            FakePlayer other = player(helper, GameType.SURVIVAL);
            hold(other, item);
            placeHeld(helper, other);
            ServerSystem system = serverAt(helper, POS).system();
            helper.assertTrue(owner.getUUID().equals(system.admin()), "keeps its administrator");
            try {
                helper.assertValueEqual(system.files().read("owner", "/home/owner/nota"), "viaja", "file");
            } catch (OsException e) {
                helper.fail(e.getMessage());
            }
            helper.setBlock(POS, Blocks.AIR);
            clearDrops(helper);
        }
        helper.succeed();
    }

    private static void bench(GameTestHelper helper) {
        var table = ModBlocks.GREEN_SEMINAR_TABLE.get().defaultBlockState().setValue(TableBlock.NETWORK, true);
        for (int i = 0; i < 3; i++) {
            helper.setBlock(POS.east(i).below(), Blocks.STONE);
            helper.setBlock(POS.east(i), table);
        }
        helper.setBlock(POS.east(3), ModBlocks.SERVER_BLOCK.get());
        helper.setBlock(POS.north(), ModBlocks.SERVER_BLOCK.get()); // Next to the first table: lower x
        for (int i = 0; i < 3; i += 2) {
            computer(helper, POS.east(i).above(), Direction.SOUTH);
            helper.setBlock(POS.east(i).above(), state(helper, POS.east(i).above())
                    .setValue(ComputerBlock.ON_TABLE, true).setValue(ComputerBlock.CONNECTED_TO_SERVER, true));
        }
        BlockPos expected = helper.absolutePos(POS.north());
        for (int i = 0; i < 3; i += 2) {
            BlockPos found = ComputerBlock.findServer(helper.getLevel(), helper.absolutePos(POS.east(i).above()));
            helper.assertTrue(expected.equals(found), "computer " + i + " uses " + found + " instead of " + expected);
        }
        helper.succeed();
    }
}
