package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.block.custom.NetworkCableBlock;
import com.github.uocraftteam.uocraft.block.custom.ServerBlockEntity;
import com.github.uocraftteam.uocraft.block.custom.TableBlock;
import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.ComputerServer;
import com.github.uocraftteam.uocraft.computer.DiskShelf;
import com.github.uocraftteam.uocraft.computer.ModDataComponents;
import com.github.uocraftteam.uocraft.computer.NetworkGraph;
import com.github.uocraftteam.uocraft.computer.VirtualFileSystem;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.connection.ConnectionType;

import com.github.uocraftteam.uocraft.computer.Chat;
import com.github.uocraftteam.uocraft.computer.Traffic;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.TagValueOutput;
import java.util.List;
import java.util.UUID;

import static com.github.uocraftteam.uocraft.gametest.TestSupport.*;

/** The operating system and the local network. */
final class NetworkTests {
    // Two computers joined by cables, with the server plugged into the first cable
    private static final BlockPos A = new BlockPos(0, 2, 1);
    private static final BlockPos CABLE = new BlockPos(1, 2, 1);
    private static final BlockPos CABLE_2 = new BlockPos(2, 2, 1);
    private static final BlockPos B = new BlockPos(3, 2, 1);
    private static final BlockPos SERVER = new BlockPos(1, 2, 0);

    private NetworkTests() {
    }

    static void addTests() {
        ModGameTests.add("os/shell_works_on_its_files", NetworkTests::shell);
        ModGameTests.add("os/limits_hold", NetworkTests::limits);
        ModGameTests.add("os/right_click_opens_and_crouching_removes", NetworkTests::opening);
        ModGameTests.add("os/requests_are_checked", NetworkTests::requests);
        ModGameTests.add("os/packets_survive_the_wire", NetworkTests::packets);
        ModGameTests.add("os/disk_is_saved", NetworkTests::saving);
        ModGameTests.add("os/disk_travels_with_the_item", NetworkTests::travelling);
        ModGameTests.add("net/cables_wire_two_computers", NetworkTests::communication);
        ModGameTests.add("net/ssh_needs_permission", NetworkTests::permissions);
        ModGameTests.add("net/cutting_a_cable_disconnects", NetworkTests::disconnection);
        ModGameTests.add("net/the_first_server_is_in_charge", NetworkTests::twoServers);
        ModGameTests.add("net/a_cable_gives_network_to_a_bench", NetworkTests::bench);
        ModGameTests.add("net/too_big_a_network_does_not_work", NetworkTests::saturation);
        ModGameTests.add("os/commands_chain_and_work_on_text", NetworkTests::textCommands);
        ModGameTests.add("os/tab_completes", NetworkTests::completion);
        ModGameTests.add("os/files_are_renamed_moved_and_copied", NetworkTests::transfers);
        ModGameTests.add("os/unowned_computers_are_claimed", NetworkTests::claiming);
        ModGameTests.add("os/creative_keeps_disks_and_servers", NetworkTests::creative);
        ModGameTests.add("os/copies_with_data_leak_nothing", NetworkTests::pickBlock);
        ModGameTests.add("os/old_shelves_still_load", NetworkTests::oldShelf);
        ModGameTests.add("net/the_portal_lists_the_webs", NetworkTests::portal);
        ModGameTests.add("net/bookmarks_are_kept_on_the_disk", NetworkTests::bookmarks);
        ModGameTests.add("net/computers_chat", NetworkTests::chat);
        ModGameTests.add("net/chat_is_bounded", NetworkTests::chatLimits, Chat.WINDOW_TICKS + 20);
        ModGameTests.add("net/traffic_follows_the_cables", NetworkTests::traffic);
        ModGameTests.add("net/names_are_not_repeated", NetworkTests::names);
    }

    private static BlockState computer() {
        return ModBlocks.COMPUTER.get().defaultBlockState()
                .setValue(ComputerBlock.MOUSE, true)
                .setValue(ComputerBlock.KEYBOARD, true)
                .setValue(ComputerBlock.MONITOR, true);
    }

    private static FakePlayer user(GameTestHelper helper, String name) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        BlockPos stand = helper.absolutePos(new BlockPos(1, 2, 3));
        player.setPos(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void wire(GameTestHelper helper) {
        helper.setBlock(SERVER, ModBlocks.SERVER_BLOCK.get());
        helper.setBlock(CABLE, ModBlocks.NETWORK_CABLE.get());
        helper.setBlock(CABLE_2, ModBlocks.NETWORK_CABLE.get());
        helper.setBlock(A, computer());
        helper.setBlock(B, computer());
    }

    private static ComputerBlockEntity machine(GameTestHelper helper, BlockPos pos) {
        return (ComputerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    private static boolean connected(GameTestHelper helper, BlockPos pos) {
        return state(helper, pos).getValue(ComputerBlock.CONNECTED_TO_SERVER);
    }

    private static ComputerReply ask(GameTestHelper helper, FakePlayer player, BlockPos pos, ComputerRequest.Op op,
                                     String argument, String data) {
        return ComputerServer.handle(player, new ComputerRequest(helper.absolutePos(pos), op, argument, data));
    }

    private static String run(GameTestHelper helper, FakePlayer player, BlockPos pos, String line) {
        ComputerReply reply = ask(helper, player, pos, ComputerRequest.Op.COMMAND, line, "");
        helper.assertTrue(reply != null, "no reply to " + line);
        return String.join("\n", reply.lines());
    }

    private static void expect(GameTestHelper helper, FakePlayer player, BlockPos pos, String line, String expected) {
        helper.assertValueEqual(run(helper, player, pos, line), expected, line);
    }

    private static void expectContains(GameTestHelper helper, FakePlayer player, BlockPos pos, String line, String part) {
        String output = run(helper, player, pos, line);
        helper.assertTrue(output.contains(part), line + " should say '" + part + "' but said: " + output);
    }

    private static void shell(GameTestHelper helper) {
        helper.setBlock(A, computer());
        FakePlayer player = user(helper, "ana");
        expect(helper, player, A, "pwd", "/home/user");
        expect(helper, player, A, "whoami", "ana");
        expect(helper, player, A, "mkdir -p docs/old", "");
        expect(helper, player, A, "cd docs", "");
        expect(helper, player, A, "pwd", "/home/user/docs");
        expect(helper, player, A, "echo one > list", "");
        expect(helper, player, A, "echo 'two  words' >> list", "");
        expect(helper, player, A, "echo \"three\" >> ./list", "");
        expect(helper, player, A, "cat ~/docs/list", "one\ntwo  words\nthree");
        expect(helper, player, A, "cat list | grep -n o", "1:one\n2:two  words");
        expect(helper, player, A, "cat list | grep -v o | wc -l", "1");
        expect(helper, player, A, "cat list | head -n 1", "one");
        expect(helper, player, A, "wc list", "3 4 21 list");
        expect(helper, player, A, "cp list copy", "");
        expect(helper, player, A, "mv copy old/", "");
        expect(helper, player, A, "ls", "list\nold/");
        expect(helper, player, A, "ls old", "copy");
        expect(helper, player, A, "rm old", "rm: cannot remove 'old': Is a directory");
        expect(helper, player, A, "rm -r old", "");
        expect(helper, player, A, "cp -r . ../docs2", "");
        expect(helper, player, A, "ls /home/user/docs2", "list");
        expect(helper, player, A, "cat nothing", "cat: nothing: No such file or directory");
        expect(helper, player, A, "cd list", "cd: list: Not a directory");
        expect(helper, player, A, "cd ..", "");
        expect(helper, player, A, "cd ../../..", "");
        expect(helper, player, A, "pwd", "/");
        expect(helper, player, A, "vim", "vim: command not found");
        expect(helper, player, A, "echo 'oops", "sh: syntax error: unterminated quoted string");
        expect(helper, player, A, "ls |", "sh: syntax error: missing command");
        expectContains(helper, player, A, "ping 10.0.0.2", "Network is unreachable");
        expectContains(helper, player, A, "ssh other", "Network is unreachable");
        expectContains(helper, player, A, "ip", "NO-CARRIER");
        expectContains(helper, player, A, "ping localhost", "3 received");
        ComputerReply clear = ask(helper, player, A, ComputerRequest.Op.COMMAND, "clear", "");
        helper.assertValueEqual(clear.kind(), ComputerReply.Kind.CLEAR, "clear");
        helper.assertValueEqual(clear.ip(), "", "no address without network");
        helper.succeed();
    }

    private static void limits(GameTestHelper helper) {
        helper.setBlock(A, computer());
        FakePlayer owner = user(helper, "ana");
        FakePlayer other = user(helper, "luis");
        machine(helper, A).setOwner(owner);

        expect(helper, other, A, "echo x > /etc/hostname", "sh: /etc/hostname: Permission denied");
        expect(helper, other, A, "rm -r /home", "rm: cannot remove '/home': Permission denied");
        expect(helper, other, A, "hostname mine", "hostname: you must be root to change the host name");
        expect(helper, other, A, "sshd off", "sshd: Permission denied");
        expect(helper, other, A, "echo x > /tmp/mine", "");
        ComputerReply denied = ask(helper, other, A, ComputerRequest.Op.WRITE, "/var/www/index.html", "hacked");
        helper.assertValueEqual(denied.error(), "Permission denied", "writing the web as a visitor");

        ComputerReply tooLarge = ask(helper, owner, A, ComputerRequest.Op.WRITE, "/tmp/big", "a".repeat(VirtualFileSystem.MAX_FILE_CHARS));
        helper.assertValueEqual(tooLarge.error(), "", "a file of the maximum size");
        expect(helper, owner, A, "cat /tmp/big >> /tmp/big", "sh: /tmp/big: File too large");
        for (int i = 0; i < 20; i++) {
            run(helper, owner, A, "cp /tmp/big /tmp/big" + i);
        }
        helper.assertTrue(machine(helper, A).disk().totalChars() <= VirtualFileSystem.MAX_TOTAL_CHARS, "total size limit");
        expectContains(helper, owner, A, "cp /tmp/big /tmp/last", "No space left on device");
        for (int i = 0; i < VirtualFileSystem.MAX_NODES; i++) {
            run(helper, owner, A, "touch /tmp/f" + i);
        }
        helper.assertValueEqual(machine(helper, A).disk().nodeCount(), VirtualFileSystem.MAX_NODES, "file count limit");
        helper.assertTrue(ask(helper, owner, A, ComputerRequest.Op.COMMAND, "a".repeat(300), "") == null, "oversized request");
        helper.assertTrue(ask(helper, owner, A, ComputerRequest.Op.WRITE, "/tmp/x", "a".repeat(5000)) == null, "oversized data");
        helper.succeed();
    }

    private static void opening(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        helper.setBlock(POS, computer());
        helper.assertTrue(use(helper, player, POS).consumesAction(), "right click should open it");
        hold(player, new ItemStack(net.minecraft.world.item.Items.STICK));
        use(helper, player, POS);
        helper.assertTrue(ComputerBlock.isComplete(state(helper, POS)), "opening keeps the accessories");

        hold(player, ItemStack.EMPTY);
        player.setShiftKeyDown(true);
        use(helper, player, POS);
        helper.assertTrue(!ComputerBlock.isComplete(state(helper, POS)), "crouching removes one");
        player.setShiftKeyDown(false);
        use(helper, player, POS);
        use(helper, player, POS);
        var state = state(helper, POS);
        helper.assertTrue(!state.getValue(ComputerBlock.MOUSE) && !state.getValue(ComputerBlock.KEYBOARD)
                && !state.getValue(ComputerBlock.MONITOR), "with a piece missing, a click removes them");
        helper.succeed();
    }

    private static void requests(GameTestHelper helper) {
        helper.setBlock(A, computer());
        FakePlayer player = user(helper, "ana");
        helper.assertTrue(ask(helper, player, A, ComputerRequest.Op.COMMAND, "pwd", "") != null, "close enough");
        helper.assertTrue(ask(helper, player, B, ComputerRequest.Op.COMMAND, "pwd", "") == null, "there is no computer");
        BlockPos far = helper.absolutePos(A).offset(20, 0, 0);
        player.setPos(far.getX(), far.getY(), far.getZ());
        helper.assertTrue(ask(helper, player, A, ComputerRequest.Op.COMMAND, "pwd", "") == null, "too far");
        player = user(helper, "ana");
        helper.setBlock(A, computer().setValue(ComputerBlock.MOUSE, false));
        helper.assertTrue(ask(helper, player, A, ComputerRequest.Op.COMMAND, "pwd", "") == null, "without mouse");
        helper.succeed();
    }

    private static void packets(GameTestHelper helper) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        var request = new ComputerRequest(new BlockPos(1, -60, 3), ComputerRequest.Op.WRITE, "/tmp/a", "uno\ndos ñ");
        ComputerRequest.STREAM_CODEC.encode(buffer, request);
        helper.assertValueEqual(ComputerRequest.STREAM_CODEC.decode(buffer), request, "request");
        var reply = new ComputerReply(new BlockPos(1, -60, 3), ComputerReply.Kind.NETWORK, "", List.of("a\tb", ""), "",
                "pc", "10.0.0.2");
        ComputerReply.STREAM_CODEC.encode(buffer, reply);
        helper.assertValueEqual(ComputerReply.STREAM_CODEC.decode(buffer), reply, "reply");
        helper.assertValueEqual(buffer.readableBytes(), 0, "nothing left over");
        buffer.release();
        helper.succeed();
    }

    private static void saving(GameTestHelper helper) {
        wire(helper);
        FakePlayer player = user(helper, "ana");
        machine(helper, A).setOwner(player);
        run(helper, player, A, "hostname alpha");
        run(helper, player, A, "mkdir /home/user/dir");
        run(helper, player, A, "echo kept > /home/user/dir/file");
        String address = ask(helper, player, A, ComputerRequest.Op.NETWORK, "", "").ip();

        var registries = helper.getLevel().registryAccess();
        ComputerBlockEntity old = machine(helper, A);
        CompoundTag tag = old.saveWithoutMetadata(registries);
        ComputerBlockEntity loaded = new ComputerBlockEntity(old.getBlockPos(), old.getBlockState());
        loaded.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
        helper.assertValueEqual(loaded.hostname(), "alpha", "host name");
        helper.assertValueEqual(loaded.diskId(), old.diskId(), "disk id");
        helper.assertValueEqual(loaded.owner(), player.getUUID(), "owner");
        helper.assertTrue(loaded.disk().isFile("/home/user/dir/file"), "file");

        ServerBlockEntity server = (ServerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(SERVER));
        ServerBlockEntity reloaded = new ServerBlockEntity(server.getBlockPos(), server.getBlockState());
        reloaded.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, registries, server.saveWithoutMetadata(registries)));
        helper.assertValueEqual("10.0.0." + reloaded.leases().get(old.diskId()).address(), address, "same address after loading");

        DiskShelf shelf = DiskShelf.get(helper.getLevel().getServer());
        UUID id = UUID.randomUUID();
        shelf.put(id, old.disk());
        var encoded = DiskShelf.TYPE.codec().encodeStart(NbtOps.INSTANCE, shelf).getOrThrow();
        DiskShelf decoded = DiskShelf.TYPE.codec().parse(NbtOps.INSTANCE, encoded).getOrThrow();
        helper.assertTrue(decoded.take(id).isFile("/home/user/dir/file"), "shelved disks are saved");
        shelf.take(id);
        helper.succeed();
    }

    private static void travelling(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        helper.setBlock(POS, computer());
        ComputerBlockEntity original = machine(helper, POS);
        run(helper, player, POS, "echo secret > /home/user/note");
        UUID disk = original.diskId();
        clearDrops(helper);
        breakBlock(helper, player, POS);

        ItemStack item = helper.getLevel()
                .getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(POS)).inflate(4)).stream()
                .map(ItemEntity::getItem)
                .filter(stack -> stack.is(ModBlocks.COMPUTER.get().asItem()))
                .findFirst().orElseThrow().copy();
        clearDrops(helper);
        helper.assertValueEqual(item.get(ModDataComponents.DISK_ID.get()), disk, "disk of the item");

        hold(player, item);
        placeHeld(helper, player);
        helper.assertValueEqual(machine(helper, POS).diskId(), disk, "disk of the placed computer");
        helper.assertTrue(machine(helper, POS).disk().isFile("/home/user/note"), "the file came back");
        helper.assertValueEqual(machine(helper, POS).owner(), player.getUUID(), "who places it owns it");

        // Untouched computers carry nothing, so that they stack
        helper.setBlock(POS, computer());
        helper.setBlock(POS, Blocks.AIR);
        helper.setBlock(POS, computer());
        clearDrops(helper);
        breakBlock(helper, player, POS);
        helper.assertTrue(helper.getLevel()
                .getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(POS)).inflate(4)).stream()
                .noneMatch(entity -> entity.getItem().has(ModDataComponents.DISK_ID.get())), "no disk on a new computer");
        helper.succeed();
    }

    private static void communication(GameTestHelper helper) {
        wire(helper);
        FakePlayer player = user(helper, "ana");
        machine(helper, A).setOwner(player);
        machine(helper, B).setOwner(player);
        run(helper, player, A, "hostname alpha");
        run(helper, player, B, "hostname beta");
        helper.assertTrue(connected(helper, A) && connected(helper, B), "both connected");
        var cable = state(helper, CABLE);
        helper.assertTrue(cable.getValue(NetworkCableBlock.ARMS.get(Direction.NORTH))
                && cable.getValue(NetworkCableBlock.ARMS.get(Direction.EAST))
                && cable.getValue(NetworkCableBlock.ARMS.get(Direction.WEST))
                && !cable.getValue(NetworkCableBlock.ARMS.get(Direction.SOUTH)), "cable arms");

        expectContains(helper, player, A, "ping beta", "3 received, 0% packet loss");
        expectContains(helper, player, A, "arp", "gateway");
        expectContains(helper, player, A, "nmap beta", "22/tcp open");
        expectContains(helper, player, A, "curl http://beta/", "Connection refused");
        expect(helper, player, A, "ping nobody", "ping: nobody: Name or service not known");
        expect(helper, player, A, "hostname beta", "hostname: 'beta' is already in use on this network");

        expectContains(helper, player, A, "ssh beta", "Connected to beta");
        ComputerReply remote = ask(helper, player, A, ComputerRequest.Op.COMMAND, "hostname", "");
        helper.assertValueEqual(remote.title(), "ana@beta:~$ ", "remote prompt");
        helper.assertValueEqual(String.join("", remote.lines()), "beta", "remote host name");
        run(helper, player, A, "echo '# Hi from beta' > /var/www/index.html");
        run(helper, player, A, "echo from-ssh > made-remotely");
        expect(helper, player, A, "exit", "Connection to beta closed.");
        helper.assertTrue(machine(helper, B).disk().isFile("/home/user/made-remotely"), "written on B");
        helper.assertTrue(!machine(helper, A).disk().exists("/home/user/made-remotely"), "not on A");

        expect(helper, player, A, "curl http://beta/", "# Hi from beta");
        expect(helper, player, A, "curl beta/none", "404 Not Found");
        ComputerReply page = ask(helper, player, A, ComputerRequest.Op.PAGE, "http://beta/", "");
        helper.assertValueEqual(page.lines(), List.of("# Hi from beta"), "page in the browser");
        helper.assertValueEqual(page.error(), "", "page without errors");
        helper.assertTrue(ask(helper, player, A, ComputerRequest.Op.NETWORK, "", "").lines().stream()
                .anyMatch(line -> line.contains("\tbeta\tcomputer\tup\tweb,ssh,")), "beta in the network window");

        run(helper, player, A, "echo payload > file");
        expectContains(helper, player, A, "scp file beta:/tmp/", "100%");
        expect(helper, player, B, "cat /tmp/file", "payload");
        expectContains(helper, player, A, "scp beta:/tmp/file back", "100%");
        expect(helper, player, A, "cat back", "payload");
        helper.succeed();
    }

    private static void permissions(GameTestHelper helper) {
        wire(helper);
        FakePlayer owner = user(helper, "ana");
        FakePlayer other = user(helper, "luis");
        machine(helper, A).setOwner(other);
        machine(helper, B).setOwner(owner);
        run(helper, owner, B, "hostname beta");
        run(helper, owner, B, "echo private > /home/user/diary");

        expect(helper, other, A, "ssh beta", "ssh: luis@beta: Permission denied (publickey)");
        expect(helper, other, A, "scp beta:diary .", "scp: luis@beta: Permission denied (publickey)");
        run(helper, owner, B, "sshd allow luis");
        expectContains(helper, other, A, "ssh beta", "Connected to beta");
        expect(helper, other, A, "cat diary", "private");
        expect(helper, other, A, "echo no > /var/www/index.html", "sh: /var/www/index.html: Permission denied");

        run(helper, owner, B, "sshd deny luis");
        expect(helper, other, A, "pwd", "Connection to beta closed by remote host.");
        expect(helper, other, A, "pwd", "/home/user");
        run(helper, owner, B, "sshd off");
        run(helper, owner, A, "pwd");
        expect(helper, owner, A, "ssh beta", "ssh: connect to host beta port 22: Connection refused");
        helper.succeed();
    }

    private static void disconnection(GameTestHelper helper) {
        wire(helper);
        FakePlayer player = user(helper, "ana");
        machine(helper, A).setOwner(player);
        machine(helper, B).setOwner(player);
        run(helper, player, B, "hostname beta");
        expectContains(helper, player, A, "ssh beta", "Connected");

        helper.runAfterDelay(3, () -> {
            helper.assertTrue(connected(helper, B), "connected");
            helper.setBlock(CABLE_2, Blocks.AIR);
        });
        helper.runAfterDelay(6, () -> {
            // Without anybody using it
            helper.assertTrue(!connected(helper, B), "B disconnected");
            helper.assertTrue(connected(helper, A), "A still connected");
            expect(helper, player, A, "pwd", "Connection to beta closed by remote host.");
            expect(helper, player, A, "ping beta", "ping: beta: Host is down");
            expectContains(helper, player, B, "ping alpha", "Network is unreachable");
            helper.setBlock(CABLE_2, ModBlocks.NETWORK_CABLE.get());
        });
        helper.runAfterDelay(9, () -> {
            helper.assertTrue(connected(helper, B), "B connected again");
            helper.setBlock(SERVER, Blocks.AIR);
        });
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(!connected(helper, A) && !connected(helper, B), "nothing without server");
            helper.succeed();
        });
    }

    private static void twoServers(GameTestHelper helper) {
        wire(helper);
        BlockPos second = CABLE_2.north();
        helper.setBlock(second, ModBlocks.SERVER_BLOCK.get());
        FakePlayer player = user(helper, "ana");
        NetworkGraph fromA = NetworkGraph.scan(helper.getLevel(), helper.absolutePos(A));
        NetworkGraph fromB = NetworkGraph.scan(helper.getLevel(), helper.absolutePos(B));
        helper.assertValueEqual(fromA.servers(), fromB.servers(), "same servers from both ends");
        helper.assertValueEqual(fromA.servers().getFirst(), helper.absolutePos(SERVER), "the one in charge");

        String a = ask(helper, player, A, ComputerRequest.Op.NETWORK, "", "").ip();
        String b = ask(helper, player, B, ComputerRequest.Op.NETWORK, "", "").ip();
        helper.assertTrue(!a.equals(b), "different addresses");
        ServerBlockEntity master = (ServerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(SERVER));
        ServerBlockEntity other = (ServerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(second));
        helper.assertValueEqual(master.leases().size(), 2, "leases of the one in charge");
        helper.assertValueEqual(other.leases().size(), 0, "leases of the other");
        helper.succeed();
    }

    private static void bench(GameTestHelper helper) {
        BlockPos table = new BlockPos(0, 2, 1);
        helper.setBlock(table, ModBlocks.GREEN_SEMINAR_TABLE.get());
        helper.setBlock(table.east(), ModBlocks.GREEN_SEMINAR_TABLE.get());
        helper.setBlock(table.above(), computer().setValue(ComputerBlock.ON_TABLE, true));
        helper.setBlock(table.east(2), ModBlocks.NETWORK_CABLE.get());
        helper.setBlock(table.east(3), ModBlocks.SERVER_BLOCK.get());

        helper.runAfterDelay(4, () -> {
            helper.assertTrue(state(helper, table).getValue(TableBlock.NETWORK), "table with network through the cable");
            helper.assertTrue(connected(helper, table.above()), "computer connected");
            helper.setBlock(table.east(2), Blocks.AIR);
        });
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(!state(helper, table).getValue(TableBlock.NETWORK), "table without network");
            helper.assertTrue(!connected(helper, table.above()), "computer disconnected");
            helper.succeed();
        });
    }

    private static void textCommands(GameTestHelper helper) {
        helper.setBlock(A, computer());
        FakePlayer player = user(helper, "ana");
        expect(helper, player, A, "echo b > l; echo a >> l && echo b >> l ; echo 10:x >> l", "");
        expect(helper, player, A, "sort l", "10:x\na\nb\nb");
        expect(helper, player, A, "sort -r -u l", "b\na\n10:x");
        expect(helper, player, A, "cat l | sort | uniq -c", "1 10:x\n1 a\n2 b");
        expect(helper, player, A, "cat l | sort | uniq -d", "b");
        expect(helper, player, A, "cat l | grep : | cut -d : -f 2", "x");
        expect(helper, player, A, "echo hello | cut -c 1-2,5", "heo");
        expect(helper, player, A, "echo hello | tr a-y b-z", "ifmmp");
        expect(helper, player, A, "echo hello | tr -d l", "heo");
        expect(helper, player, A, "echo x | tr z-a b", "tr: invalid range");
        // It used to hang the server: the last character there is, at the end of a range
        expect(helper, player, A, "echo hello | tr -d \uFF80-\uFFFF", "hello");
        expect(helper, player, A, "cut -f 0 l", "cut: invalid list: 0");
        expect(helper, player, A, "sort -x l", "sort: invalid option -- 'x'");
        expect(helper, player, A, "cd nowhere && echo no", "cd: nowhere: No such file or directory");
        expect(helper, player, A, "cat nothing || echo yes", "cat: nothing: No such file or directory\nyes");
        expect(helper, player, A, "grep zzz l && echo no; echo after", "after");
        expect(helper, player, A, "pwd || echo no", "/home/user");
        expect(helper, player, A, "mkdir d && touch d/note.txt d/other", "");
        expect(helper, player, A, "find . -name '*.txt'", "./d/note.txt\n./readme.txt");
        expect(helper, player, A, "find d -type f", "d/note.txt\nd/other");
        expect(helper, player, A, "find / -name ww? -type d", "/var/www");
        expectContains(helper, player, A, "find nowhere", "No such file or directory");
        expectContains(helper, player, A, "man sort", "usage: sort");
        expect(helper, player, A, "man vim", "man: No manual entry for vim");
        expect(helper, player, A, "; ls", "sh: syntax error near unexpected token ';'");
        expect(helper, player, A, "ls && ", "sh: syntax error: missing command");
        expect(helper, player, A, "ls & ls", "sh: syntax error near unexpected token '&'");
        expect(helper, player, A, "a;a;a;a;a;a;a;a;a", "sh: command line too long");
        expect(helper, player, A, "echo 'a;b&&c'", "a;b&&c");
        helper.succeed();
    }

    private static void completion(GameTestHelper helper) {
        wire(helper);
        FakePlayer player = user(helper, "ana");
        machine(helper, A).setOwner(player);
        machine(helper, B).setOwner(player);
        run(helper, player, B, "hostname beta");
        run(helper, player, A, "mkdir docs; touch data.txt");

        ComputerReply one = ask(helper, player, A, ComputerRequest.Op.COMPLETE, "cat do", "");
        helper.assertValueEqual(one.title(), "cat docs/", "a folder");
        helper.assertValueEqual(one.lines(), List.of("cat do"), "no choices");
        ComputerReply several = ask(helper, player, A, ComputerRequest.Op.COMPLETE, "cat d", "");
        helper.assertValueEqual(several.lines(), List.of("cat d", "data.txt", "docs/"), "choices");
        helper.assertValueEqual(ask(helper, player, A, ComputerRequest.Op.COMPLETE, "tracer", "").title(), "traceroute ", "a command");
        helper.assertValueEqual(ask(helper, player, A, ComputerRequest.Op.COMPLETE, "ls; hostn", "").title(), "ls; hostname ", "after ;");
        helper.assertValueEqual(ask(helper, player, A, ComputerRequest.Op.COMPLETE, "ssh be", "").title(), "ssh beta ", "a computer");
        helper.assertValueEqual(ask(helper, player, A, ComputerRequest.Op.COMPLETE, "cat zz", "").title(), "cat zz", "nothing");
        helper.succeed();
    }

    private static void transfers(GameTestHelper helper) {
        helper.setBlock(A, computer());
        FakePlayer owner = user(helper, "ana");
        FakePlayer other = user(helper, "luis");
        machine(helper, A).setOwner(owner);
        run(helper, owner, A, "mkdir docs; echo one > a; echo two > b");
        String a = "/home/user/a";

        helper.assertValueEqual(ask(helper, owner, A, ComputerRequest.Op.MOVE, a, "/home/user/b").error(), "File exists", "never over another");
        helper.assertValueEqual(ask(helper, owner, A, ComputerRequest.Op.COPY, a, a).error(), "", "copy next to itself");
        expect(helper, owner, A, "cat a-copy", "one");
        helper.assertValueEqual(ask(helper, owner, A, ComputerRequest.Op.MOVE, a, "/home/user/docs/c").error(), "", "moved");
        expect(helper, owner, A, "cat docs/c; ls", "one\na-copy\nb\ndocs/\nreadme.txt");
        helper.assertTrue(!ask(helper, owner, A, ComputerRequest.Op.MOVE, "/home/user/nothing", "/tmp/x").error().isEmpty(), "no source");
        helper.assertTrue(!ask(helper, owner, A, ComputerRequest.Op.COPY, "/home/user/docs", "/home/user/docs/in").error().isEmpty(),
                "into itself");
        helper.assertTrue(!ask(helper, owner, A, ComputerRequest.Op.MOVE, a, "/tmp/" + "n".repeat(60)).error().isEmpty(), "name too long");

        helper.assertValueEqual(ask(helper, other, A, ComputerRequest.Op.MOVE, "/etc/hostname", "/tmp/h").error(),
                "Permission denied", "visitors cannot move system files");
        helper.assertValueEqual(ask(helper, other, A, ComputerRequest.Op.COPY, "/home/user/b", "/var/www/x").error(),
                "Permission denied", "nor write outside home");
        helper.assertValueEqual(ask(helper, other, A, ComputerRequest.Op.COPY, "/home/user/b", "/tmp/b").error(), "", "but may copy to /tmp");
        helper.succeed();
    }

    private static void claiming(GameTestHelper helper) {
        helper.setBlock(A, computer());
        FakePlayer first = user(helper, "ana");
        FakePlayer second = user(helper, "luis");
        helper.assertTrue(machine(helper, A).owner() == null, "placed by nobody");
        run(helper, first, A, "pwd");
        helper.assertValueEqual(machine(helper, A).owner(), first.getUUID(), "the first to use it keeps it");
        run(helper, second, A, "pwd");
        helper.assertValueEqual(machine(helper, A).owner(), first.getUUID(), "and nobody takes it");
        expect(helper, second, A, "hostname mine", "hostname: you must be root to change the host name");
        helper.succeed();
    }

    private static ItemStack droppedStack(GameTestHelper helper, ItemLike item) {
        return helper.getLevel()
                .getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(POS)).inflate(4)).stream()
                .map(ItemEntity::getItem)
                .filter(stack -> stack.is(item.asItem()))
                .findFirst().map(ItemStack::copy).orElse(ItemStack.EMPTY);
    }

    private static void creative(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.CREATIVE);
        helper.setBlock(POS, computer());
        run(helper, player, POS, "echo secret > note");
        clearDrops(helper);
        breakBlock(helper, player, POS);
        ItemStack computer = droppedStack(helper, ModBlocks.COMPUTER.get());
        helper.assertTrue(computer.has(ModDataComponents.DISK_ID.get()), "a used computer drops in creative");
        clearDrops(helper);
        hold(player, computer);
        placeHeld(helper, player);
        helper.assertTrue(machine(helper, POS).disk().isFile("/home/user/note"), "with its files");

        // A new one does not litter
        helper.setBlock(POS, Blocks.AIR);
        helper.setBlock(POS, computer());
        clearDrops(helper);
        breakBlock(helper, player, POS);
        helper.assertTrue(droppedStack(helper, ModBlocks.COMPUTER.get()).isEmpty(), "nothing for an unused one");

        for (GameType type : new GameType[]{GameType.CREATIVE, GameType.SURVIVAL}) {
            player = player(helper, type);
            helper.setBlock(POS, ModBlocks.SERVER_BLOCK.get());
            ServerBlockEntity server = (ServerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(POS));
            UUID disk = UUID.randomUUID();
            var lease = server.lease(disk, "kept", java.util.Set.of(disk));
            clearDrops(helper);
            breakBlock(helper, player, POS);
            ItemStack item = droppedStack(helper, ModBlocks.SERVER_BLOCK.get());
            helper.assertTrue(item.has(ModDataComponents.DISK_ID.get()), "the server item remembers, " + type);
            clearDrops(helper);
            hold(player, item);
            placeHeld(helper, player);
            server = (ServerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(POS));
            helper.assertValueEqual(server.leases().get(disk), lease, "same addresses, " + type);
            helper.setBlock(POS, Blocks.AIR);
        }
        clearDrops(helper);
        helper.succeed();
    }

    private static void pickBlock(GameTestHelper helper) {
        wire(helper);
        FakePlayer player = user(helper, "ana");
        machine(helper, A).setOwner(player);
        run(helper, player, A, "echo secret > note");
        for (BlockPos pos : List.of(A, SERVER)) {
            var entity = helper.getLevel().getBlockEntity(helper.absolutePos(pos));
            var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
            // What the creative pick of a block with its data sends to the client
            entity.saveCustomOnly(output);
            entity.removeComponentsFromTag(output);
            helper.assertTrue(output.buildResult().isEmpty(), "nothing of " + pos + ": " + output.buildResult());
        }
        helper.succeed();
    }

    private static void oldShelf(GameTestHelper helper) {
        var disk = new VirtualFileSystem();
        UUID id = UUID.randomUUID();
        DiskShelf shelf = DiskShelf.TYPE.codec().parse(NbtOps.INSTANCE, oldShelfData(id, disk)).getOrThrow();
        helper.assertTrue(shelf.take(id) != null, "a shelf saved before servers were shelved");
        helper.assertTrue(shelf.takeServer(id) == null, "with no servers");

        UUID server = UUID.randomUUID();
        var lease = new ServerBlockEntity.Lease(UUID.randomUUID(), 7, "pc");
        shelf.putServer(server, List.of(lease));
        var encoded = DiskShelf.TYPE.codec().encodeStart(NbtOps.INSTANCE, shelf).getOrThrow();
        DiskShelf decoded = DiskShelf.TYPE.codec().parse(NbtOps.INSTANCE, encoded).getOrThrow();
        helper.assertValueEqual(decoded.takeServer(server), List.of(lease), "shelved servers are saved");
        helper.succeed();
    }

    /** The shelf as the previous version saved it: only the list of disks. */
    private static CompoundTag oldShelfData(UUID id, VirtualFileSystem disk) {
        CompoundTag entry = new CompoundTag();
        entry.put("id", UUIDUtil.CODEC.encodeStart(NbtOps.INSTANCE, id).getOrThrow());
        entry.put("disk", VirtualFileSystem.CODEC.encodeStart(NbtOps.INSTANCE, disk).getOrThrow());
        ListTag list = new ListTag();
        list.add(entry);
        CompoundTag tag = new CompoundTag();
        tag.put("disks", list);
        return tag;
    }

    private static void portal(GameTestHelper helper) {
        wire(helper);
        FakePlayer player = user(helper, "ana");
        machine(helper, A).setOwner(player);
        machine(helper, B).setOwner(player);
        run(helper, player, A, "hostname alpha");
        run(helper, player, B, "hostname beta");
        expect(helper, player, A, "curl http://gateway/", "# Network portal");
        run(helper, player, B, "echo '# Beta [web] (x)' > /var/www/index.html");
        expect(helper, player, A, "curl gateway", "# Network portal\n- [Beta  web   x](beta/) - beta");
        expect(helper, player, A, "curl gateway/other", "404 Not Found");
        ComputerReply page = ask(helper, player, A, ComputerRequest.Op.PAGE, "http://gateway/", "");
        helper.assertValueEqual(page.lines(), List.of("- [Beta  web   x](beta/) - beta"), "in the browser");
        helper.assertValueEqual(page.error(), "", "no error");
        helper.assertValueEqual(ask(helper, player, A, ComputerRequest.Op.PAGE, "http://gateway/x", "").error(), "not_found", "only the list");
        helper.setBlock(CABLE, Blocks.AIR);
        helper.assertValueEqual(ask(helper, player, A, ComputerRequest.Op.PAGE, "http://gateway/", "").error(), "no_network", "without cable");
        helper.succeed();
    }

    private static void bookmarks(GameTestHelper helper) {
        helper.setBlock(A, computer());
        FakePlayer player = user(helper, "ana");
        ComputerReply added = ask(helper, player, A, ComputerRequest.Op.BOOKMARK, "http://beta/", "");
        helper.assertValueEqual(added.lines(), List.of("http://beta/"), "added");
        helper.assertTrue(machine(helper, A).disk().isFile(ComputerServer.BOOKMARKS_FILE), "on the disk");
        helper.assertValueEqual(ask(helper, player, A, ComputerRequest.Op.BOOKMARK, "http://beta/", "").lines(), List.of(), "removed");
        helper.assertValueEqual(ask(helper, player, A, ComputerRequest.Op.BOOKMARK, "not an address!", "").lines(), List.of(), "invalid");
        for (int i = 0; i < ComputerServer.MAX_BOOKMARKS; i++) {
            ask(helper, player, A, ComputerRequest.Op.BOOKMARK, "http://pc" + i + "/", "");
        }
        ComputerReply full = ask(helper, player, A, ComputerRequest.Op.BOOKMARK, "http://more/", "");
        helper.assertValueEqual(full.error(), "No space left on device", "limit");
        helper.assertValueEqual(full.lines().size(), ComputerServer.MAX_BOOKMARKS, "kept");
        helper.succeed();
    }

    private static void chat(GameTestHelper helper) {
        wire(helper);
        FakePlayer ana = user(helper, "ana");
        FakePlayer luis = user(helper, "luis");
        machine(helper, A).setOwner(ana);
        machine(helper, B).setOwner(luis);
        run(helper, ana, A, "hostname alpha");
        run(helper, luis, B, "hostname beta");

        expect(helper, ana, A, "msg beta hello there", "");
        helper.assertValueEqual(Chat.history(machine(helper, B)), List.of("alpha|beta|ana|hello there"), "received");
        helper.assertValueEqual(Chat.history(machine(helper, A)), List.of("alpha|beta|ana|hello there"), "kept by the sender");
        helper.assertValueEqual(Chat.unread(machine(helper, B)), 1, "unread");
        helper.assertValueEqual(Chat.unread(machine(helper, A)), 0, "nothing new for the sender");
        ComputerReply opened = ask(helper, luis, B, ComputerRequest.Op.CHAT_OPEN, "", "");
        helper.assertValueEqual(opened.lines().size(), 1, "history in the window");
        helper.assertValueEqual(Chat.unread(machine(helper, B)), 0, "read");
        helper.assertValueEqual(ask(helper, luis, B, ComputerRequest.Op.CHAT_SEND, "all", "a|b").error(), "", "to everyone");
        helper.assertValueEqual(Chat.history(machine(helper, A)).getLast(), "beta|all|luis|a|b", "bars in the text");

        expectContains(helper, ana, A, "msg nobody hi", "Name or service not known");
        expectContains(helper, ana, A, "msg alpha hi", "cannot receive");
        expectContains(helper, ana, A, "msg gateway hi", "cannot receive");
        expectContains(helper, ana, A, "msg beta", "usage");

        helper.assertValueEqual(ask(helper, ana, B, ComputerRequest.Op.MESG, "n", "").error(), "Permission denied", "only the owner");
        helper.assertValueEqual(ask(helper, luis, B, ComputerRequest.Op.MESG, "maybe", "").error(), "Invalid argument", "y or n");
        expect(helper, luis, B, "mesg n; mesg", "is n");
        expectContains(helper, ana, A, "msg beta hi", "messages disabled");
        expectContains(helper, ana, A, "msg all hi", "nobody is listening");
        expect(helper, luis, B, "mesg y", "");

        helper.setBlock(CABLE_2, Blocks.AIR);
        expectContains(helper, ana, A, "msg beta hi", "Host is down");
        expectContains(helper, luis, B, "msg alpha hi", "Network is unreachable");
        helper.assertValueEqual(Chat.history(machine(helper, B)).size(), 2, "nothing arrives without cable");
        helper.succeed();
    }

    private static void chatLimits(GameTestHelper helper) {
        wire(helper);
        FakePlayer player = user(helper, "eva");
        machine(helper, A).setOwner(player);
        machine(helper, B).setOwner(player);
        helper.assertTrue(ask(helper, player, A, ComputerRequest.Op.CHAT_SEND, "all", "x".repeat(Chat.MAX_TEXT + 1))
                .error().equals("message too long"), "long message");
        helper.assertValueEqual(ask(helper, player, A, ComputerRequest.Op.CHAT_SEND, "all", "  ").error(), "empty message", "empty");
        for (int i = 0; i < Chat.MAX_PER_WINDOW; i++) {
            helper.assertValueEqual(ask(helper, player, A, ComputerRequest.Op.CHAT_SEND, "all", "n" + i).error(), "", "message " + i);
        }
        helper.assertValueEqual(ask(helper, player, A, ComputerRequest.Op.CHAT_SEND, "all", "more").error(),
                "too many messages, wait a moment", "rate limit");
        helper.runAfterDelay(Chat.WINDOW_TICKS + 1, () -> {
            helper.assertValueEqual(ask(helper, player, A, ComputerRequest.Op.CHAT_SEND, "all", "later").error(), "", "later");
            FakePlayer[] others = new FakePlayer[8];
            for (int i = 0; i < others.length; i++) {
                others[i] = user(helper, "p" + i);
                for (int j = 0; j < Chat.MAX_PER_WINDOW; j++) {
                    ask(helper, others[i], A, ComputerRequest.Op.CHAT_SEND, "all", i + " " + j);
                }
            }
            helper.assertValueEqual(Chat.history(machine(helper, B)).size(), Chat.MAX_MESSAGES, "bounded history");
            helper.assertValueEqual(Chat.unread(machine(helper, B)), Chat.MAX_MESSAGES, "bounded count");
            helper.succeed();
        });
    }

    private static void traffic(GameTestHelper helper) {
        wire(helper);
        FakePlayer player = user(helper, "ana");
        machine(helper, A).setOwner(player);
        machine(helper, B).setOwner(player);
        run(helper, player, B, "hostname beta");
        var level = helper.getLevel();
        List<BlockPos> path = NetworkGraph.path(level, helper.absolutePos(A), helper.absolutePos(B));
        helper.assertValueEqual(path, List.of(helper.absolutePos(A), helper.absolutePos(CABLE), helper.absolutePos(CABLE_2),
                helper.absolutePos(B)), "the way");
        expectContains(helper, player, A, "traceroute beta", "2 cable segments");
        expectContains(helper, player, A, "traceroute gateway", "1 cable segment");
        expectContains(helper, player, A, "traceroute localhost", "0 cable segments");
        expectContains(helper, player, A, "traceroute nobody", "Name or service not known");
        helper.runAfterDelay(Traffic.COOLDOWN + 1, () -> {
            helper.assertTrue(Traffic.show(level, path), "shown");
            helper.assertTrue(!Traffic.show(level, path), "not again at once");
            helper.assertTrue(!Traffic.show(level, List.of(path.getFirst())), "nothing to show");
            helper.setBlock(CABLE, Blocks.AIR);
            helper.assertTrue(NetworkGraph.path(level, helper.absolutePos(A), helper.absolutePos(B)).isEmpty(), "cut");
            expectContains(helper, player, A, "traceroute beta", "Network is unreachable");
            helper.succeed();
        });
    }

    private static void names(GameTestHelper helper) {
        wire(helper);
        FakePlayer player = user(helper, "ana");
        machine(helper, A).setOwner(player);
        machine(helper, B).setOwner(player);
        run(helper, player, A, "hostname same");
        expect(helper, player, B, "hostname same", "hostname: 'same' is already in use on this network");
        expectContains(helper, player, B, "hostname Bad_Name", "invalid host name");
        expectContains(helper, player, B, "hostname gateway", "invalid host name");
        // Writing the file by hand cannot make two machines answer to one name
        run(helper, player, B, "echo same > /etc/hostname");
        List<String> names = ask(helper, player, A, ComputerRequest.Op.NETWORK, "", "").lines().stream()
                .map(line -> line.split("\t")[1]).sorted().toList();
        helper.assertValueEqual(names, List.of("gateway", "same", "same-2"), "different names");

        // A computer that is off keeps its name
        run(helper, player, B, "hostname other");
        run(helper, player, A, "pwd");
        helper.setBlock(CABLE_2, Blocks.AIR);
        expect(helper, player, A, "hostname other", "hostname: 'other' is already in use on this network");
        helper.succeed();
    }

    private static void saturation(GameTestHelper helper) {
        BlockPos first = new BlockPos(0, 4, 0);
        BlockPos last = first.offset(7, 8, 7); // 8 x 9 x 8 cables, more than the limit
        for (BlockPos pos : BlockPos.betweenClosed(first, last)) {
            helper.setBlock(pos.immutable(), ModBlocks.NETWORK_CABLE.get());
        }
        helper.setBlock(first.below(), ModBlocks.SERVER_BLOCK.get());
        NetworkGraph graph = NetworkGraph.scan(helper.getLevel(), helper.absolutePos(last));
        helper.assertTrue(graph.saturated() && !graph.online(), "saturated from one end");
        helper.assertTrue(!NetworkGraph.scan(helper.getLevel(), helper.absolutePos(first)).online(), "and from the other");
        for (BlockPos pos : BlockPos.betweenClosed(first, last)) {
            helper.setBlock(pos.immutable(), Blocks.AIR);
        }
        helper.setBlock(first.below(), Blocks.AIR);
        helper.succeed();
    }
}
