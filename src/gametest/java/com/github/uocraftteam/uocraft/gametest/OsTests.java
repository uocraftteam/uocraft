package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.block.custom.ModDataComponents;
import com.github.uocraftteam.uocraft.block.custom.ServerBlockEntity;
import com.github.uocraftteam.uocraft.block.custom.TableBlock;
import com.github.uocraftteam.uocraft.os.DiskData;
import com.github.uocraftteam.uocraft.os.DiskStore;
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
import java.util.Optional;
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
        ModGameTests.add("os/long_bench_agrees_on_one_server", OsTests::longBench);
        ModGameTests.add("os/shell_chains_and_text_tools", OsTests::tools);
        ModGameTests.add("os/shell_completes_names", OsTests::completion);
        ModGameTests.add("os/groups_give_access", OsTests::groups);
        ModGameTests.add("os/tasks_are_handed_in_and_graded", OsTests::tasks);
        ModGameTests.add("os/tasks_keep_students_out", OsTests::taskCheats);
        ModGameTests.add("os/tasks_from_the_window", OsTests::taskRequests);
        ModGameTests.add("os/files_are_renamed_and_copied", OsTests::moves);
        ModGameTests.add("os/old_disks_are_migrated", OsTests::legacy);
        ModGameTests.add("os/disk_store_is_bounded", OsTests::store);
    }

    // ---- the shell ----

    /** A server system with alice, its administrator, and bob. */
    private static final class Machine implements Shell.Network {
        final ServerSystem system = new ServerSystem();
        String cwd = "";
        String user = "";
        long time;
        int mails;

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
            Shell.Result result = new Shell(system, this, user, cwd, time).run(line);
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
            mails++;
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
        helper.assertTrue(tag.contains("disk_id") && !tag.contains("disk"), "the block only keeps the id: " + tag);
        BlockEntity loaded = BlockEntity.loadStatic(server.getBlockPos(), server.getBlockState(), tag, registries);
        loaded.setLevel(helper.getLevel());
        ServerSystem system = ((ServerBlockEntity) loaded).system();
        helper.assertTrue(system == server.system(), "the same disk");

        // And what the world saves of it loads as it was
        var encoded = DiskData.CODEC.encodeStart(NbtOps.INSTANCE, system.save()).getOrThrow();
        ServerSystem back = ServerSystem.load(DiskData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());
        helper.assertTrue(back.save().equals(system.save()), "codec");
        helper.assertTrue(back.admin().equals(a.player.getUUID()), "same administrator");
        try {
            helper.assertValueEqual(back.files().read(a.user(), "/home/" + a.user() + "/nota"), "guardado\n", "content");
            helper.assertValueEqual(back.files().get(a.user(), "/home/" + a.user() + "/nota").mode(), 0600, "mode");
        } catch (OsException e) {
            helper.fail(e.getMessage());
        }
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
            try {
                ServerSystem system = serverAt(helper, POS).mount();
                system.login(owner.getUUID(), "owner", "eii-test");
                system.files().write("owner", "/home/owner/nota", "viaja", false);
            } catch (OsException e) {
                helper.fail(e.getMessage());
            }
            helper.assertTrue(owner.getUUID().equals(serverAt(helper, POS).system().admin()), "who places it administers it");

            breakBlock(helper, owner, POS);
            ItemStack item = droppedServer(helper);
            helper.assertTrue(item.has(ModDataComponents.SERVER_ID.get()), "id on the item in " + gameType);
            helper.assertTrue(!item.has(ModDataComponents.DISK.get()), "no files on the item");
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

        // A server nobody logged into has no disk yet, but still remembers who placed it
        FakePlayer owner = player(helper, GameType.SURVIVAL);
        hold(owner, new ItemStack(ModBlocks.SERVER_BLOCK.get()));
        placeHeld(helper, owner);
        breakBlock(helper, owner, POS);
        FakePlayer other = player(helper, GameType.SURVIVAL);
        hold(other, droppedServer(helper));
        placeHeld(helper, other);
        helper.assertTrue(owner.getUUID().equals(serverAt(helper, POS).system().admin()), "not the second one to place it");
        clearDrops(helper);
        helper.succeed();
    }

    /** A disk as the first version saved it: whole, and without groups. */
    private static DiskData oldDisk(UUID alice, UUID bob) {
        List<DiskData.Entry> entries = new ArrayList<>();
        entries.add(new DiskData.Entry("/home", true, "root", 0755, 0, 1, "", ""));
        entries.add(new DiskData.Entry("/home/alice", true, "alice", 0755, 0, 2, "", ""));
        entries.add(new DiskData.Entry("/home/alice/privado", false, "alice", 0600, 0, 3, "secreto", ""));
        entries.add(new DiskData.Entry("/home/alice/publico", false, "alice", 0644, 0, 4, "hola", ""));
        return new DiskData(alice.toString(), 4,
                List.of(new DiskData.User(alice.toString(), "alice"), new DiskData.User(bob.toString(), "bob")),
                entries, Optional.empty());
    }

    private static void checkMigrated(GameTestHelper helper, ServerSystem system) {
        try {
            helper.assertValueEqual(system.files().read("alice", "/home/alice/privado"), "secreto", "file");
            helper.assertValueEqual(system.files().get("alice", "/home/alice/privado").mode(), 0600, "mode");
            helper.assertValueEqual(system.files().read("bob", "/home/alice/publico"), "hola", "others still read");
        } catch (OsException e) {
            helper.fail(e.getMessage());
        }
        helper.assertTrue(system.files().find("bob", "/home/alice/privado") != null, "bob sees it exists");
        try {
            system.files().read("bob", "/home/alice/privado");
            helper.fail("bob read a private file");
        } catch (OsException expected) {
            // Still private
        }
        helper.assertTrue(system.inGroup("alice", ServerSystem.TEACHERS), "the administrator teaches");
        helper.assertTrue(system.inGroup("bob", ServerSystem.STUDENTS), "the others are students");
    }

    private static void legacy(GameTestHelper helper) {
        UUID alice = UUID.randomUUID();
        DiskData old = oldDisk(alice, UUID.randomUUID());
        var encoded = DiskData.CODEC.encodeStart(NbtOps.INSTANCE, old).getOrThrow();
        helper.assertTrue(!encoded.toString().contains("group"), "the old format has no groups: " + encoded);

        // Saved in a block of the world
        helper.setBlock(POS, ModBlocks.SERVER_BLOCK.get());
        ServerBlockEntity server = serverAt(helper, POS);
        var registries = helper.getLevel().registryAccess();
        var tag = server.saveWithFullMetadata(registries);
        tag.put("disk", encoded);
        var loaded = (ServerBlockEntity) BlockEntity.loadStatic(server.getBlockPos(), server.getBlockState(), tag, registries);
        loaded.setLevel(helper.getLevel());
        checkMigrated(helper, loaded.system());
        var after = loaded.saveWithFullMetadata(registries);
        helper.assertTrue(after.contains("disk_id") && !after.contains("disk"), "moved to the world: " + after);

        // Saved on an item
        helper.setBlock(POS, Blocks.AIR);
        ItemStack item = new ItemStack(ModBlocks.SERVER_BLOCK.get());
        item.set(ModDataComponents.DISK.get(), old);
        FakePlayer other = player(helper, GameType.SURVIVAL);
        hold(other, item);
        placeHeld(helper, other);
        checkMigrated(helper, serverAt(helper, POS).system());
        helper.assertTrue(alice.equals(serverAt(helper, POS).system().admin()), "same administrator");
        helper.succeed();
    }

    private static void store(GameTestHelper helper) {
        DiskStore store = new DiskStore();
        ServerSystem first = new ServerSystem();
        UUID id = store.add(first);
        for (int i = 1; i < OsLimits.MAX_DISKS; i++) {
            helper.assertTrue(store.add(new ServerSystem()) != null, "room for " + i);
        }
        helper.assertTrue(store.add(new ServerSystem()) == null, "full");
        helper.assertTrue(store.get(id) == first, "none was thrown away");
        helper.succeed();
    }

    private static void tools(GameTestHelper helper) {
        Machine m = new Machine(helper);
        expect(helper, m, "mkdir d && cd d; pwd", "/home/alice/d\n");
        expect(helper, m, "cat nada && echo no", "cat: nada: No such file or directory\n");
        expect(helper, m, "cat nada || echo si", "cat: nada: No such file or directory\nsi\n");
        expect(helper, m, "false || false || echo c; true && echo d", "c\nd\n");
        expect(helper, m, "echo 'a;b&&c'", "a;b&&c\n");
        expect(helper, m, "echo x;", "x\n");
        expect(helper, m, "&& echo", "sh: syntax error near '&&'\n");
        expect(helper, m, "echo a &", "sh: syntax error near '&'\n");
        expect(helper, m, "echo $USER '$USER' \"$HOME\" $NADA", "alice $USER /home/alice $NADA\n");
        expect(helper, m, "cd ~; echo $PWD", "/home/alice\n");
        expect(helper, m, "echo 3 > n; echo 10 >> n; echo 3 >> n", "");
        expect(helper, m, "sort n", "10\n3\n3\n");
        expect(helper, m, "sort -n n", "3\n3\n10\n");
        expect(helper, m, "sort -rnu n", "10\n3\n");
        expect(helper, m, "sort n | uniq -c", "1 10\n2 3\n");
        expect(helper, m, "wc -w < n", "3\n");
        expect(helper, m, "echo ana:12:x | cut -d : -f 1,3", "ana:x\n");
        expect(helper, m, "echo abcdef | cut -c 2-4", "bcd\n");
        expect(helper, m, "echo hola | tr a-z A-Z", "HOLA\n");
        expect(helper, m, "echo hola | tr -d o", "hla\n");
        // A range up to the last character there is, and more ranges than a set holds
        expect(helper, m, "echo a\uFFFFb | tr -d '\uFFF0-\uFFFF'", "ab\n");
        expect(helper, m, "echo hola | tr '\uFF00-\uFFFF' x", "hola\n");
        expect(helper, m, "echo hola | tr -d '" + "\uFF00-\uFFFF".repeat(60) + "'", "hola\n");
        expect(helper, m, "echo x | cut -f 0", "usage: cut -d C -f N | -c N-M [file...]\n");
        expect(helper, m, "find . -name 'n*'", "./n\n");
        expect(helper, m, "find d /tmp", "d\n/tmp\n");
        expect(helper, m, "find /root", "find: '/root': Permission denied\n/root\n");
        helper.assertTrue(m.run("man grep").startsWith("grep [-ivnc]"), "man");
        expect(helper, m, "man nada", "No manual entry for nada\n");
        // Many stars are matched in bounded time
        expect(helper, m, "touch " + "a".repeat(30) + "; find . -name " + "*a".repeat(20) + "b", "");
        helper.succeed();
    }

    private static void completes(GameTestHelper helper, Machine machine, String line, String addition, int choices) {
        var got = new Shell(machine.system, machine, machine.user, machine.cwd, 0).complete(line);
        helper.assertTrue(got.addition().equals(addition) && got.choices().size() == choices,
                "Tab on '" + line + "' gave " + got);
    }

    private static void completion(GameTestHelper helper) {
        Machine m = new Machine(helper);
        expect(helper, m, "mkdir apuntes; touch aviso.txt 'con espacio'", "");
        completes(helper, m, "who", "", 2);
        completes(helper, m, "whoa", "mi ", 0);
        completes(helper, m, "ls | gre", "p ", 0);
        completes(helper, m, "cat a", "", 2);
        completes(helper, m, "cat ap", "untes/", 0);
        completes(helper, m, "cat con", "\\ espacio ", 0);
        completes(helper, m, "cd /ho", "me/", 0);
        completes(helper, m, "cat ~/av", "iso.txt ", 0);
        completes(helper, m, "cat /root/", "", 0);
        completes(helper, m, "cat zz", "", 0);
        helper.succeed();
    }

    private static void groups(GameTestHelper helper) {
        Machine m = new Machine(helper);
        expect(helper, m, "groups", "alice profesores sudo\n");
        expect(helper, m, "groups bob", "bob alumnos\n");
        expect(helper, m, "echo plan > /tmp/plan; chgrp profesores /tmp/plan; chmod 640 /tmp/plan", "");
        helper.assertTrue(m.run("ls -l /tmp").contains("-rw-r----- alice    profesores"), "ls shows the group");
        m.as("bob");
        expect(helper, m, "cat /tmp/plan", "cat: /tmp/plan: Permission denied\n");
        expect(helper, m, "usermod -aG profesores bob", "usermod: Permission denied\n");
        expect(helper, m, "sudo usermod -aG profesores bob", "bob is not in the sudoers file.\n");
        expect(helper, m, "chgrp alumnos /tmp/plan", "chgrp: changing group of '/tmp/plan': Operation not permitted\n");
        m.as("alice");
        expect(helper, m, "sudo usermod -aG profesores bob", "");
        expect(helper, m, "sudo usermod -aG wheel bob", "usermod: group 'wheel' does not exist\n");
        expect(helper, m, "sudo usermod -aG alumnos nadie", "usermod: user 'nadie' does not exist\n");
        helper.assertTrue(m.run("cat /etc/group").contains("profesores:x:alice,bob"), "/etc/group");
        m.as("bob");
        expect(helper, m, "cat /tmp/plan", "plan\n");
        expect(helper, m, "echo mas >> /tmp/plan", "sh: /tmp/plan: Permission denied\n");
        m.as("alice");
        expect(helper, m, "chmod g+w /tmp/plan; sudo usermod -rG profesores bob", "");
        m.as("bob");
        expect(helper, m, "echo mas >> /tmp/plan", "sh: /tmp/plan: Permission denied\n");
        helper.succeed();
    }

    private static void tasks(GameTestHelper helper) {
        Machine m = new Machine(helper);
        expect(helper, m, "tasks", "No tasks.\n");
        expect(helper, m, "task add -d 3 'Practica 1' 'Entrega un script'", "Task 1 created.\n");
        m.as("bob");
        expect(helper, m, "tasks", "1  Practica 1  (day 3)  [pending]\n");
        expect(helper, m, "echo version1 > p1; submit 1 p1", "Handed in p1 for task 1.\n");
        expect(helper, m, "echo version2 > p1; submit 1 p1", "Handed in p1 for task 1.\n");
        expect(helper, m, "rm p1; tasks", "1  Practica 1  (day 3)  [handed in]\n");
        m.as("alice");
        expect(helper, m, "cat /var/tasks/1/entregas/bob", "version2\n");
        helper.assertTrue(m.run("tasks 1").contains("bob: handed in"), "teacher sees it");
        expect(helper, m, "grade 1 bob 11", "grade: The grade goes from 0 to 10, with one decimal at most\n");
        expect(helper, m, "grade 1 bob 7,5 bien pero justo", "Graded bob.\n");
        helper.assertValueEqual(m.mails, 1, "bob is told");
        m.as("bob");
        expect(helper, m, "tasks", "1  Practica 1  (day 3)  [grade 7.5]\n");
        helper.assertTrue(m.run("tasks 1").contains("bob: grade 7.5 - bien pero justo"), "own grade");
        helper.assertTrue(m.run("mail").contains("7.5/10"), "mail");
        expect(helper, m, "echo v3 > p1; submit 1 p1", "submit: Already graded\n");

        // The deadline is the end of that day of the world
        m.as("alice").run("task add -d 2 Corta nada");
        m.as("bob").time = 24000 * 2;
        expect(helper, m, "submit 2 p1", "submit: The deadline was day 2\n");
        expect(helper, m, "tasks | grep Corta", "2  Corta  (day 2)  [missed]\n");
        m.as("alice");
        expect(helper, m, "task add -d 1 Tarde nada", "task: That day is already past\n");
        expect(helper, m, "task rm 2; tasks | wc -l", "1\n");
        for (int i = 0; i < OsLimits.MAX_TASKS - 1; i++) {
            m.run("task add t" + i + " x");
        }
        expect(helper, m, "task add de_mas x", "task: Too many tasks\n");
        helper.assertTrue(m.run("task add " + "a".repeat(OsLimits.MAX_TASK_TITLE + 1) + " x").startsWith("task: The title"), "title");

        // Tasks do not count against the files of the users
        helper.assertValueEqual(m.system.files().usedChars() < 1000, true, "apart");
        ServerSystem back = ServerSystem.load(m.system.save());
        helper.assertTrue(back.save().equals(m.system.save()), "saved with the disk");
        helper.succeed();
    }

    private static void taskCheats(GameTestHelper helper) {
        Machine m = new Machine(helper);
        try {
            m.system.login(UUID.randomUUID(), "Carol", "eii-test");
        } catch (OsException e) {
            helper.fail(e.getMessage());
        }
        m.run("task add Examen 'Sin copiar'");
        m.as("bob").run("echo respuestas > e; submit 1 e");
        m.as("alice").run("grade 1 bob 5");

        m.as("carol");
        String entry = "/var/tasks/1/entregas/bob";
        String mark = "/var/tasks/1/notas/bob";
        for (String command : List.of("cat " + entry, "ls /var/tasks/1/entregas", "cp " + entry + " mia",
                "submit 1 " + entry, "grep res " + entry, "cat " + mark, "find /var/tasks/1/entregas -name '*'")) {
            String got = m.run(command);
            helper.assertTrue(got.contains("Permission denied") && !got.contains("respuestas"), command + ": " + got);
        }
        helper.assertTrue(!m.run("tasks 1").contains("bob"), "a student only sees their own");
        expect(helper, m, "grade 1 bob 0", "grade: Permission denied: only for profesores\n");
        expect(helper, m, "task add a b", "task: Permission denied: only for profesores\n");
        expect(helper, m, "task rm 1", "task: Permission denied: only for profesores\n");

        m.as("bob");
        expect(helper, m, "echo 10 > " + mark, "sh: " + mark + ": Read-only file system\n");
        expect(helper, m, "chmod 777 " + mark, "chmod: cannot change '" + mark + "': Permission denied\n");
        expect(helper, m, "rm " + mark, "rm: cannot remove '" + mark + "': Read-only file system\n");

        // Not even the administrator changes them by hand
        m.as("alice");
        expect(helper, m, "echo 10 | sudo tee " + mark, "tee: " + mark + ": Read-only file system\n10\n");
        expect(helper, m, "sudo rm -r /var", "rm: cannot remove '/var': Read-only file system\n");
        expect(helper, m, "sudo mv /var /tmp/v", "mv: cannot move '/var': Read-only file system\n");
        expect(helper, m, "sudo cp e /var/tasks/x", "cp: cannot copy 'e': No such file or directory\n");
        expect(helper, m, "sudo mkdir /var/tasks/x", "mkdir: cannot create directory '/var/tasks/x': Read-only file system\n");
        expect(helper, m, "cat " + mark, "5\n\n");

        // A teacher who is also a student cannot grade themselves
        expect(helper, m, "sudo usermod -aG alumnos alice; echo yo > y; submit 1 y", "Handed in y for task 1.\n");
        expect(helper, m, "grade 1 alice 10", "grade: You cannot grade yourself\n");
        expect(helper, m, "grade 1 carol 10", "grade: carol has not handed in that task\n");
        helper.succeed();
    }

    private static void taskRequests(GameTestHelper helper) {
        room(helper);
        Terminal teacher = new Terminal(helper, POS.south());
        Terminal student = new Terminal(helper, POS.east());

        student.send(OsRequestPayload.TASK_ADD, "Trampa", "x", 0);
        helper.assertValueEqual((int) student.last(OsReplyPayload.RESULT).number(), 1, "refused");
        teacher.send(OsRequestPayload.TASK_ADD, "Practica", "linea 1\nlinea 2", 0);
        helper.assertTrue(teacher.last(OsReplyPayload.TASKS).data().contains("1\tPractica"), "listed");

        student.exec("echo hecho > trabajo");
        student.send(OsRequestPayload.TASK_SUBMIT, "trabajo", "", 1);
        helper.assertTrue(student.last(OsReplyPayload.TASK).data().contains("work\t" + student.user() + "\t1"), "handed in");
        student.send(OsRequestPayload.TASK_GRADE, student.user(), "10\n", 1);
        helper.assertValueEqual((int) student.last(OsReplyPayload.RESULT).number(), 1, "a student cannot grade");

        teacher.send(OsRequestPayload.TASK_GRADE, student.user(), "9\nmuy bien", 1);
        helper.assertValueEqual((int) student.last(OsReplyPayload.NOTICE).number(), OsReplyPayload.NEW_MAIL, "told");
        student.send(OsRequestPayload.TASK, "", "", 1);
        String detail = student.last(OsReplyPayload.TASK).data();
        helper.assertTrue(detail.contains("\t9\tmuy bien") && detail.contains("text\tlinea 2"), detail);
        helper.assertTrue(!detail.contains("work\t" + teacher.user() + "\t"), "nobody else");

        student.send(OsRequestPayload.TASK_REMOVE, "", "", 1);
        helper.assertValueEqual((int) student.last(OsReplyPayload.RESULT).number(), 1, "a student cannot delete");
        student.send(OsRequestPayload.TASK, "", "", 99);
        helper.assertValueEqual(student.last(OsReplyPayload.RESULT).data(), "No such task", "bad id");

        helper.setBlock(POS, Blocks.AIR);
        teacher.replies.clear();
        teacher.send(OsRequestPayload.TASKS, "", "", 0);
        teacher.last(OsReplyPayload.OFFLINE);
        helper.assertTrue(teacher.replies.stream().noneMatch(r -> r.kind() == OsReplyPayload.TASKS), "no network");
        helper.succeed();
    }

    private static void moves(GameTestHelper helper) {
        room(helper);
        Terminal a = new Terminal(helper, POS.south());
        a.exec("mkdir d; echo uno > d/f; echo dos > g");
        a.send(OsRequestPayload.COPY, "d", "d2", 0);
        helper.assertValueEqual(a.exec("cat d2/f"), "uno\n", "copied");
        a.send(OsRequestPayload.MOVE, "g", "h", 0);
        helper.assertValueEqual(a.exec("cat h"), "dos\n", "renamed");
        a.send(OsRequestPayload.MOVE, "h", "d/f", 0);
        helper.assertValueEqual((int) a.last(OsReplyPayload.RESULT).number(), 1, "nothing is overwritten");
        a.send(OsRequestPayload.MOVE, "h", "/etc/h", 0);
        helper.assertValueEqual(a.last(OsReplyPayload.RESULT).data(), "h: Permission denied", "no permission");
        a.send(OsRequestPayload.COMPLETE, "", "cat d2/", 0);
        helper.assertValueEqual(a.last(OsReplyPayload.COMPLETE).data(), "f \n", "completed");
        // A screen opened again asks to be where it was
        a.send(OsRequestPayload.HELLO, "", a.exec("cd d2; pwd").strip(), 0);
        helper.assertTrue(a.last(OsReplyPayload.HELLO).target().endsWith("/d2"), "same directory");
        a.send(OsRequestPayload.HELLO, "", "/root", 0);
        helper.assertTrue(!a.last(OsReplyPayload.HELLO).target().endsWith("/root"), "only where one may be");
        helper.succeed();
    }

    private static void longBench(GameTestHelper helper) {
        var table = ModBlocks.GREEN_SEMINAR_TABLE.get().defaultBlockState().setValue(TableBlock.NETWORK, true);
        // High up, clear of the other tests
        BlockPos start = POS.above(30);
        int length = 80;
        for (int i = 0; i < length; i++) {
            helper.setBlock(start.east(i), table);
        }
        helper.setBlock(start.west(), ModBlocks.SERVER_BLOCK.get());
        helper.setBlock(start.east(length), ModBlocks.SERVER_BLOCK.get());
        BlockPos expected = helper.absolutePos(start.west());
        for (int i : new int[]{0, 40, length - 1}) {
            BlockPos at = start.east(i).above();
            computer(helper, at, Direction.SOUTH);
            helper.setBlock(at, state(helper, at)
                    .setValue(ComputerBlock.ON_TABLE, true).setValue(ComputerBlock.CONNECTED_TO_SERVER, true));
            BlockPos found = ComputerBlock.findServer(helper.getLevel(), helper.absolutePos(at));
            helper.assertTrue(expected.equals(found), "computer " + i + " uses " + found + " instead of " + expected);
        }
        helper.runAfterDelay(6, () -> {
            for (int i = 0; i < length; i++) {
                helper.assertTrue(state(helper, start.east(i)).getValue(TableBlock.NETWORK), "network at " + i);
            }
            for (int i = -1; i <= length; i++) {
                helper.setBlock(start.east(i).above(), Blocks.AIR);
                helper.setBlock(start.east(i), Blocks.AIR);
            }
            helper.succeed();
        });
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
