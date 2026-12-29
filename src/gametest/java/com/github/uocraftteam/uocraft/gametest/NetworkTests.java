package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.block.custom.ServerBlockEntity;
import com.github.uocraftteam.uocraft.item.ModDataComponents;
import com.github.uocraftteam.uocraft.item.ModItems;
import com.github.uocraftteam.uocraft.network.ComputerActionPayload;
import com.github.uocraftteam.uocraft.network.ComputerReplyPayload;
import com.github.uocraftteam.uocraft.network.ComputerStatePayload;
import com.github.uocraftteam.uocraft.network.ServerActions;
import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.kernel.Kernel;
import com.github.uocraftteam.uocraft.os.kernel.Terminal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.UUID;

import static com.github.uocraftteam.uocraft.gametest.TestSupport.*;

/** Computers in the world: network cards, messages between computers, redstone, saving and requests of players. */
final class NetworkTests {
    private static final BlockPos FIRST = POS;
    private static final BlockPos SERVER = POS.east(2);
    private static final BlockPos SECOND = POS.east(4);

    private NetworkTests() {
    }

    static void addTests() {
        ModGameTests.add("network/card_links_and_unlinks_computers", NetworkTests::card);
        ModGameTests.add("network/computers_exchange_messages", NetworkTests::messages);
        ModGameTests.add("network/breaking_the_server_disconnects", NetworkTests::serverBroken);
        ModGameTests.add("network/server_behind_and_table_still_connect", NetworkTests::cables);
        ModGameTests.add("network/computer_redstone_is_real", NetworkTests::redstone);
        ModGameTests.add("network/example_scripts_work", NetworkTests::examples);
        ModGameTests.add("network/computer_and_server_are_saved", NetworkTests::saving);
        ModGameTests.add("network/requests_of_players_are_checked", NetworkTests::requests);
        ModGameTests.add("network/library_of_the_server", NetworkTests::library);
        ModGameTests.add("network/broken_computers_keep_their_disk", NetworkTests::keptDisk);
        ModGameTests.add("network/broken_servers_keep_their_data", NetworkTests::keptServer);
        ModGameTests.add("network/sensors_read_the_world", NetworkTests::sensors);
        ModGameTests.add("network/screens_are_sent_in_pieces", NetworkTests::pieces);
        ModGameTests.add("network/data_of_the_previous_version_loads", NetworkTests::previousFormat);
    }

    private static ComputerBlockEntity computer(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockEntity(pos, ComputerBlockEntity.class);
    }

    private static ComputerBlockEntity place(GameTestHelper helper, BlockPos pos, String name) {
        helper.setBlock(pos.below(), Blocks.STONE);
        helper.setBlock(pos, ModBlocks.COMPUTER.get().defaultBlockState()
                .setValue(ComputerBlock.MONITOR, true)
                .setValue(ComputerBlock.KEYBOARD, true)
                .setValue(ComputerBlock.MOUSE, true));
        ComputerBlockEntity computer = computer(helper, pos);
        computer.boot();
        computer.setHostname(name);
        return computer;
    }

    /** Two computers linked to the same server, which they do not touch. */
    private static void placeNetwork(GameTestHelper helper) {
        helper.setBlock(SERVER, ModBlocks.SERVER_BLOCK.get());
        place(helper, FIRST, "alpha").setLink(helper.absolutePos(SERVER));
        place(helper, SECOND, "beta").setLink(helper.absolutePos(SERVER));
    }

    private static boolean connected(GameTestHelper helper, BlockPos pos) {
        return state(helper, pos).getValue(ComputerBlock.CONNECTED_TO_SERVER);
    }

    private static Terminal terminal(GameTestHelper helper, BlockPos pos) {
        Kernel kernel = computer(helper, pos).kernel();
        return kernel.terminals().isEmpty() ? kernel.openTerminal() : kernel.terminals().getFirst();
    }

    private static void run(GameTestHelper helper, BlockPos pos) {
        computer(helper, pos).kernel().run(Limits.COMPUTER_BUDGET * 4);
    }

    /** Types a line and lets the computer work. Returns what appeared on the screen. */
    private static String type(GameTestHelper helper, BlockPos pos, String line) {
        Terminal terminal = terminal(helper, pos);
        int before = terminal.screen().length();
        computer(helper, pos).kernel().type(terminal.id(), line);
        run(helper, pos);
        return terminal.screen().substring(before);
    }

    private static void contains(GameTestHelper helper, String text, String expected) {
        helper.assertTrue(text.contains(expected), "expected <" + expected + "> in <" + text + ">");
    }

    private static void card(GameTestHelper helper) {
        helper.setBlock(SERVER, ModBlocks.SERVER_BLOCK.get());
        place(helper, FIRST, "alpha");
        helper.assertTrue(!connected(helper, FIRST), "nothing connects them yet");
        FakePlayer player = player(helper, GameType.SURVIVAL);
        ItemStack card = new ItemStack(ModItems.NETWORK_CARD.get());
        hold(player, card);

        use(helper, player, FIRST);
        helper.assertTrue(!connected(helper, FIRST), "an empty card does nothing");
        use(helper, player, SERVER);
        helper.assertTrue(card.has(ModDataComponents.LINKED_SERVER.get()), "the card remembers the server");
        use(helper, player, FIRST);
        helper.assertTrue(connected(helper, FIRST), "linked");
        use(helper, player, FIRST);
        helper.assertTrue(!connected(helper, FIRST), "used again it unlinks");

        BlockPos far = helper.absolutePos(FIRST).east(Limits.CARD_RANGE + 1);
        card.set(ModDataComponents.LINKED_SERVER.get(), GlobalPos.of(helper.getLevel().dimension(), far));
        use(helper, player, FIRST);
        helper.assertTrue(!computer(helper, FIRST).hasLink(), "out of range");
        helper.succeed();
    }

    private static void messages(GameTestHelper helper) {
        placeNetwork(helper);
        helper.assertTrue(connected(helper, FIRST) && connected(helper, SECOND), "both connected");
        contains(helper, type(helper, FIRST, "hosts"), "alpha (this computer)\nbeta\n");

        type(helper, SECOND, "msg=$(recv 7); echo \"got $msg\"");
        helper.assertTrue(computer(helper, SECOND).kernel().busy(terminal(helper, SECOND)), "waiting for a message");
        type(helper, FIRST, "send beta 7 hello there");
        run(helper, SECOND);
        contains(helper, terminal(helper, SECOND).screen(), "got hello there\n");

        // Messages wait in the server until they are read
        type(helper, SECOND, "send alpha 8 one; send all 8 two");
        contains(helper, type(helper, FIRST, "recv -s 8; recv -s 8"), "beta: one\nbeta: two\n");

        contains(helper, type(helper, FIRST, "send gamma 1 x"), "send: gamma: Unknown host");
        contains(helper, type(helper, FIRST, "send beta 0 x"), "send: 0: invalid port");
        contains(helper, type(helper, FIRST, "i=0; while send beta 9 x; do i=$((i+1)); done; echo $i"), "Queue full\n" + Limits.MAX_QUEUE + "\n");
        contains(helper, type(helper, FIRST, "hostname beta"), "name already in use");
        helper.succeed();
    }

    private static void serverBroken(GameTestHelper helper) {
        placeNetwork(helper);
        type(helper, SECOND, "recv 3");
        helper.setBlock(SERVER, Blocks.AIR);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(!connected(helper, FIRST) && !connected(helper, SECOND), "both disconnected");
            helper.assertTrue(!computer(helper, FIRST).hasLink(), "the link is forgotten");
            contains(helper, type(helper, FIRST, "send beta 1 x"), "send: Network is unreachable");
            run(helper, SECOND);
            contains(helper, terminal(helper, SECOND).screen(), "recv: Network is unreachable");

            // Breaking a computer takes it out of the network
            helper.setBlock(SERVER, ModBlocks.SERVER_BLOCK.get());
            computer(helper, FIRST).setLink(helper.absolutePos(SERVER));
            computer(helper, SECOND).setLink(helper.absolutePos(SERVER));
            helper.setBlock(SECOND, Blocks.AIR);
            contains(helper, type(helper, FIRST, "send beta 1 x"), "beta: Unknown host");
            helper.succeed();
        });
    }

    private static void cables(GameTestHelper helper) {
        // A computer faces north by default: behind it is south
        place(helper, FIRST, "alpha");
        helper.setBlock(FIRST.south(), ModBlocks.SERVER_BLOCK.get());
        helper.setBlock(SECOND.below(), ModBlocks.GREEN_SEMINAR_TABLE.get());
        helper.setBlock(SECOND, ModBlocks.COMPUTER.get().defaultBlockState().setValue(ComputerBlock.ON_TABLE, true));
        helper.setBlock(SECOND.below().west(), ModBlocks.SERVER_BLOCK.get());
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(connected(helper, FIRST), "server behind");
            helper.assertTrue(connected(helper, SECOND), "server next to the table");
            computer(helper, SECOND).setHostname("beta");
            // Different servers, different networks
            contains(helper, type(helper, FIRST, "send beta 1 x"), "beta: Unknown host");

            // The card wins over the cable
            computer(helper, FIRST).setLink(helper.absolutePos(SECOND.below().west()));
            contains(helper, type(helper, FIRST, "hosts"), "beta\n");
            helper.succeed();
        });
    }

    private static void redstone(GameTestHelper helper) {
        place(helper, FIRST, "alpha");
        helper.setBlock(FIRST.south(), Blocks.REDSTONE_LAMP);
        type(helper, FIRST, "redstone set back 15");
        helper.assertTrue(state(helper, FIRST.south()).getValue(RedstoneLampBlock.LIT), "the lamp behind is on");
        helper.setBlock(FIRST.east(), Blocks.REDSTONE_BLOCK);
        contains(helper, type(helper, FIRST, "redstone get left; redstone get right"), "15\n0\n");
        contains(helper, type(helper, FIRST, "redstone set back 16"), "the power goes from 0 to 15");
        contains(helper, type(helper, FIRST, "redstone get middle"), "unknown side");

        // Only one change per side and tick: the second one waits for the next tick
        type(helper, FIRST, "redstone set back 0; redstone set back 7");
        helper.runAfterDelay(8, () -> {
            run(helper, FIRST);
            helper.assertValueEqual(computer(helper, FIRST).redstoneOutput(computer(helper, FIRST).side("back")), 7, "output");
            helper.succeed();
        });
    }

    private static void examples(GameTestHelper helper) {
        placeNetwork(helper);
        helper.setBlock(SECOND.south(), Blocks.REDSTONE_LAMP);

        // Remote switch
        type(helper, SECOND, "sh /usr/share/examples/switch.sh listen back");
        type(helper, FIRST, "sh /usr/share/examples/switch.sh beta on");
        run(helper, SECOND);
        helper.assertTrue(state(helper, SECOND.south()).getValue(RedstoneLampBlock.LIT), "switched on from the other computer");
        computer(helper, SECOND).kernel().interrupt(1);

        // Chat
        type(helper, SECOND, "sh /usr/share/examples/chat.sh alpha");
        type(helper, FIRST, "sh /usr/share/examples/chat.sh");
        type(helper, FIRST, "hi beta");
        run(helper, SECOND);
        contains(helper, terminal(helper, SECOND).screen(), "alpha: hi beta\n");
        type(helper, SECOND, "hi yourself");
        run(helper, FIRST);
        contains(helper, terminal(helper, FIRST).screen(), "beta: hi yourself\n");
        computer(helper, FIRST).kernel().endInput(1);
        run(helper, FIRST);
        helper.assertValueEqual(computer(helper, FIRST).kernel().processes().size(), 1, "processes once the chat is left");

        // Clock
        computer(helper, SECOND).kernel().interrupt(1);
        type(helper, SECOND, "sh /usr/share/examples/clock.sh");
        contains(helper, terminal(helper, SECOND).screen(), "1  Day ");
        ComputerBlockEntity clock = computer(helper, SECOND);
        helper.assertValueEqual(clock.redstoneOutput(clock.side("back")), 15, "the clock starts with a pulse");
        helper.runAfterDelay(14, () -> {
            run(helper, SECOND);
            helper.assertValueEqual(clock.redstoneOutput(clock.side("back")), 0, "half a second later it is off");
            helper.succeed();
        });
    }

    private static void saving(GameTestHelper helper) {
        placeNetwork(helper);
        type(helper, FIRST, "echo keep me > notes; echo 'echo started > /tmp/up' > /etc/rc.local; send beta 4 later");
        var registries = helper.getLevel().registryAccess();
        ComputerBlockEntity computer = computer(helper, FIRST);
        BlockEntity loaded = BlockEntity.loadStatic(computer.getBlockPos(), computer.getBlockState(),
                computer.saveWithFullMetadata(registries), registries);
        helper.assertTrue(loaded instanceof ComputerBlockEntity, "loaded");
        ComputerBlockEntity copy = (ComputerBlockEntity) loaded;
        helper.assertValueEqual(copy.hostname(), "alpha", "name");
        helper.assertValueEqual(copy.link(), helper.absolutePos(SERVER), "link");
        helper.assertValueEqual(copy.kernel().files().read("/home/student/notes"), "keep me\n", "file");
        helper.assertValueEqual(copy.kernel().processes().size(), 0, "processes are not saved");
        helper.assertTrue(!copy.kernel().history().isEmpty(), "history");

        // Putting the copy in the world is what loading a chunk does: rc.local runs again
        helper.getLevel().setBlockEntity(copy);
        copy.serverTick();
        helper.assertValueEqual(copy.kernel().files().read("/tmp/up"), "started\n", "rc.local ran");

        BlockPos server = helper.absolutePos(SERVER);
        ServerBlockEntity old = helper.getBlockEntity(SERVER, ServerBlockEntity.class);
        BlockEntity restored = BlockEntity.loadStatic(server, old.getBlockState(), old.saveWithFullMetadata(registries), registries);
        helper.getLevel().setBlockEntity((ServerBlockEntity) restored);
        contains(helper, type(helper, SECOND, "recv 4; hosts"), "later\nbeta (this computer)\nalpha\n");
        helper.succeed();
    }

    private static void requests(GameTestHelper helper) {
        ComputerBlockEntity computer = place(helper, FIRST, "alpha");
        BlockPos pos = computer.getBlockPos();
        FakePlayer player = player(helper, GameType.SURVIVAL);
        use(helper, player, FIRST);

        ServerActions.apply(new ComputerActionPayload(pos, ComputerActionPayload.Action.NEW_TERMINAL, 0, "", ""), player);
        helper.assertValueEqual(computer.kernel().terminals().size(), 1, "a terminal for whoever is next to it");

        var write = new ComputerActionPayload(pos, ComputerActionPayload.Action.WRITE, 0, "a.sh", "echo hi\n");
        helper.assertValueEqual(ServerActions.apply(write, player).kind(), ComputerReplyPayload.Kind.SAVED, "saved");
        var listing = ServerActions.apply(new ComputerActionPayload(pos, ComputerActionPayload.Action.LIST, 0, "~", ""), player);
        helper.assertValueEqual(listing.content(), "f a.sh\n", "listing");
        var denied = ServerActions.apply(new ComputerActionPayload(pos, ComputerActionPayload.Action.DELETE, 0, "/usr/share", ""), player);
        helper.assertValueEqual(denied.kind(), ComputerReplyPayload.Kind.ERROR, "system files cannot be removed");

        player.setPos(player.getX() + 40, player.getY(), player.getZ());
        helper.assertTrue(ServerActions.apply(write, player) == null, "too far away");
        ServerActions.apply(new ComputerActionPayload(pos, ComputerActionPayload.Action.NEW_TERMINAL, 0, "", ""), player);
        helper.assertValueEqual(computer.kernel().terminals().size(), 1, "no terminal from far away");
        player.setPos(player.getX() - 40, player.getY(), player.getZ());

        helper.setBlock(FIRST, state(helper, FIRST).setValue(ComputerBlock.MOUSE, false));
        helper.assertTrue(ServerActions.apply(write, player) == null, "without a mouse the computer cannot be used");
        helper.succeed();
    }

    private static ComputerReplyPayload ask(FakePlayer player, ComputerBlockEntity computer,
                                            ComputerActionPayload.Action action, String text, String content) {
        return ServerActions.apply(new ComputerActionPayload(computer.getBlockPos(), action, 0, text, content), player);
    }

    private static void library(GameTestHelper helper) {
        placeNetwork(helper);
        type(helper, FIRST, "echo 'echo hello from alpha' > hello.sh; pkg publish hello.sh greets");
        contains(helper, type(helper, SECOND, "pkg list"), "hello v1 (alpha) greets\n");
        contains(helper, type(helper, SECOND, "pkg remove hello"), "only its author");
        contains(helper, type(helper, SECOND, "echo 'echo mine' > hello.sh; pkg publish hello.sh"), "only its author");
        contains(helper, type(helper, FIRST, "pkg publish hello.sh greets again; pkg list"), "hello v2 (alpha) greets again\n");
        type(helper, SECOND, "rm hello.sh; pkg install hello");
        contains(helper, type(helper, SECOND, "hello"), "\nhello from alpha\n");

        ServerBlockEntity server = helper.getBlockEntity(SERVER, ServerBlockEntity.class);
        UUID author = UUID.randomUUID();
        for (int i = 0; i < Limits.MAX_PACKAGES_PER_AUTHOR; i++) {
            helper.assertTrue(server.publish(author, "x", "p" + i, "", ":") == null, "published");
        }
        helper.assertTrue(server.publish(author, "x", "onemore", "", ":") != null, "limit per author");

        ComputerBlockEntity second = computer(helper, SECOND);
        FakePlayer player = player(helper, GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(second.getBlockPos().south()));
        var listed = ask(player, second, ComputerActionPayload.Action.PACKAGES, "", "");
        helper.assertValueEqual(listed.kind(), ComputerReplyPayload.Kind.PACKAGES, "library");
        contains(helper, listed.content(), "hello\talpha\t2\t0\tgreets again");
        helper.assertValueEqual(ask(player, second, ComputerActionPayload.Action.UNPUBLISH, "hello", "").kind(),
                ComputerReplyPayload.Kind.ERROR, "not the author");
        helper.assertValueEqual(ask(player, second, ComputerActionPayload.Action.PUBLISH, "/usr/none", "").kind(),
                ComputerReplyPayload.Kind.ERROR, "no such script");

        // Renaming and copying from the files window
        ask(player, second, ComputerActionPayload.Action.WRITE, "a", "text");
        helper.assertValueEqual(ask(player, second, ComputerActionPayload.Action.MOVE, "a", "b").kind(),
                ComputerReplyPayload.Kind.SAVED, "moved");
        ask(player, second, ComputerActionPayload.Action.COPY, "b", "c");
        helper.assertValueEqual(second.kernel().files().read("/home/student/c"), "text", "copied");
        helper.assertValueEqual(ask(player, second, ComputerActionPayload.Action.COPY, "b", "c").kind(),
                ComputerReplyPayload.Kind.ERROR, "not over another file");

        second.setLink(null);
        helper.assertValueEqual(ask(player, second, ComputerActionPayload.Action.PACKAGES, "", "").kind(),
                ComputerReplyPayload.Kind.ERROR, "without network");
        contains(helper, type(helper, SECOND, "pkg install hello"), "Network is unreachable");
        helper.succeed();
    }

    private static ItemStack droppedStack(GameTestHelper helper, Item item) {
        return helper.getLevel()
                .getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(POS)).inflate(4))
                .stream()
                .map(ItemEntity::getItem)
                .filter(stack -> stack.is(item))
                .findFirst().orElse(ItemStack.EMPTY)
                .copy();
    }

    private static void keptDisk(GameTestHelper helper) {
        for (GameType mode : new GameType[]{GameType.SURVIVAL, GameType.CREATIVE}) {
            clearDrops(helper);
            helper.setBlock(FIRST, Blocks.AIR);
            FakePlayer player = player(helper, mode);
            hold(player, new ItemStack(ModBlocks.COMPUTER.get()));
            placeHeld(helper, player);
            type(helper, FIRST, "echo precious > notes; hostname keeper");
            UUID id = computer(helper, FIRST).diskId();
            hold(player, ItemStack.EMPTY);
            breakBlock(helper, player, FIRST);
            ItemStack item = droppedStack(helper, ModBlocks.COMPUTER.get().asItem());
            helper.assertTrue(id.equals(item.get(ModDataComponents.DISK_ID.get())), mode + ": the item has the identifier " + id + " in " + item + " " + item.getComponentsPatch()
                    + " " + dropped(helper, ModBlocks.COMPUTER.get().asItem()));
            helper.assertTrue(!item.getComponentsPatch().toString().contains("precious"), "and nothing else");
            clearDrops(helper);

            ItemStack copy = item.copy();
            hold(player, item);
            placeHeld(helper, player);
            helper.assertValueEqual(computer(helper, FIRST).kernel().files().read("/home/student/notes"), "precious\n", "disk");
            helper.assertValueEqual(computer(helper, FIRST).hostname(), "keeper", "name");
            helper.setBlock(FIRST, Blocks.AIR);

            // A copy of the item made while the disk is in use does not duplicate it
            clearDrops(helper);
            helper.setBlock(FIRST, Blocks.AIR);
        }
        // A computer with nothing on it drops an item like a new one
        FakePlayer player = player(helper, GameType.SURVIVAL);
        clearDrops(helper);
        hold(player, new ItemStack(ModBlocks.COMPUTER.get()));
        placeHeld(helper, player);
        hold(player, ItemStack.EMPTY);
        breakBlock(helper, player, FIRST);
        helper.assertTrue(ItemStack.isSameItemSameComponents(droppedStack(helper, ModBlocks.COMPUTER.get().asItem()),
                new ItemStack(ModBlocks.COMPUTER.get())), "stacks with new ones");
        helper.succeed();
    }

    private static void keptServer(GameTestHelper helper) {
        placeNetwork(helper);
        type(helper, FIRST, "echo ':' > keep.sh; pkg publish keep.sh; send beta 4 later");
        ServerBlockEntity server = helper.getBlockEntity(SERVER, ServerBlockEntity.class);
        var data = server.collectComponents();
        UUID id = data.get(ModDataComponents.DISK_ID.get());
        helper.assertTrue(id != null, "the item would carry the identifier");
        helper.setBlock(SERVER, Blocks.AIR);
        helper.setBlock(SERVER, ModBlocks.SERVER_BLOCK.get());
        ItemStack item = new ItemStack(ModBlocks.SERVER_BLOCK.get());
        item.applyComponents(data);
        helper.getBlockEntity(SERVER, ServerBlockEntity.class).applyComponentsFromItemStack(item);
        computer(helper, FIRST).setLink(helper.absolutePos(SERVER));
        computer(helper, SECOND).setLink(helper.absolutePos(SERVER));
        contains(helper, type(helper, SECOND, "pkg list; recv 4"), "keep v1 (alpha) \nlater\n");
        helper.succeed();
    }

    private static void sensors(GameTestHelper helper) {
        ComputerBlockEntity computer = place(helper, FIRST, "alpha");
        helper.assertValueEqual(computer.sensor("players"), "0", "nobody");
        contains(helper, type(helper, FIRST, "sensor weather; sensor light; sensor time"), "\n");
        helper.assertTrue(computer.sensor("time").matches("\\d\\d:\\d\\d"), "time");
        helper.assertTrue(computer.sensor("position") == null, "no such sensor");
        helper.assertTrue(computer.beep(12), "a beep");
        helper.assertTrue(!computer.beep(12), "not twice in a tick");
        helper.succeed();
    }

    private static void pieces(GameTestHelper helper) {
        var term = new ComputerStatePayload.Term(1, 0, 6, "hello\n", false);
        var longer = new ComputerStatePayload.Term(1, 0, 12, "hello\nworld\n", false);
        var piece = longer.since(6);
        helper.assertValueEqual(piece.screen(), "world\n", "only what is new");
        helper.assertValueEqual(piece.merge(term).screen(), "hello\nworld\n", "joined");
        // Who already has more, because the computer was opened in between, gets the same
        helper.assertValueEqual(piece.merge(longer).screen(), "hello\nworld\n", "received twice");
        var trimmed = new ComputerStatePayload.Term(1, 0, 12, "world\n", false).since(6);
        helper.assertValueEqual(trimmed.merge(term).screen(), "world\n", "the start of the screen is dropped");
        helper.assertValueEqual(longer.since(12).merge(longer).screen(), "hello\nworld\n", "nothing new");
        var cleared = new ComputerStatePayload.Term(1, 1, 2, "$ ", false);
        helper.assertValueEqual(cleared.since(0).merge(longer).screen(), "$ ", "after clear");
        helper.succeed();
    }

    private static void previousFormat(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        ComputerBlockEntity computer = place(helper, FIRST, "alpha");
        CompoundTag tag = computer.saveWithFullMetadata(registries);
        ComputerBlockEntity copy = (ComputerBlockEntity) BlockEntity.loadStatic(computer.getBlockPos(),
                computer.getBlockState(), tag, registries);
        helper.assertValueEqual(copy.diskId(), computer.diskId(), "identifier");

        // The first version of the server saved neither an identifier nor a library
        helper.setBlock(SERVER, ModBlocks.SERVER_BLOCK.get());
        ServerBlockEntity server = helper.getBlockEntity(SERVER, ServerBlockEntity.class);
        CompoundTag old = server.saveWithFullMetadata(registries);
        old.remove("uuid");
        old.remove("packages");
        ServerBlockEntity loaded = (ServerBlockEntity) BlockEntity.loadStatic(server.getBlockPos(),
                server.getBlockState(), old, registries);
        helper.assertTrue(loaded != null && loaded.packages(UUID.randomUUID()).isEmpty(), "loads with an empty library");
        helper.succeed();
    }
}
