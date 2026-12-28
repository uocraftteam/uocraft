package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.block.custom.ServerBlockEntity;
import com.github.uocraftteam.uocraft.item.ModDataComponents;
import com.github.uocraftteam.uocraft.item.ModItems;
import com.github.uocraftteam.uocraft.network.ComputerActionPayload;
import com.github.uocraftteam.uocraft.network.ComputerReplyPayload;
import com.github.uocraftteam.uocraft.network.ServerActions;
import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.kernel.Kernel;
import com.github.uocraftteam.uocraft.os.kernel.Terminal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;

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
}
