package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.ComputerServer;
import com.github.uocraftteam.uocraft.computer.Limits;
import com.github.uocraftteam.uocraft.computer.User;
import com.github.uocraftteam.uocraft.computer.kernel.Terminal;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.github.uocraftteam.uocraft.gametest.TestSupport.state;

/** Two computers joined by cables, and players who type in them. */
final class ClassroomSupport {
    /** The server is plugged into the first cable. */
    static final BlockPos A = new BlockPos(0, 2, 1);
    static final BlockPos CABLE = new BlockPos(1, 2, 1);
    static final BlockPos CABLE_2 = new BlockPos(2, 2, 1);
    static final BlockPos B = new BlockPos(3, 2, 1);
    static final BlockPos SERVER = new BlockPos(1, 2, 0);

    private ClassroomSupport() {
    }

    static BlockState computer() {
        return ModBlocks.COMPUTER.get().defaultBlockState()
                .setValue(ComputerBlock.MOUSE, true)
                .setValue(ComputerBlock.KEYBOARD, true)
                .setValue(ComputerBlock.MONITOR, true);
    }

    static FakePlayer user(GameTestHelper helper, String name) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        BlockPos stand = helper.absolutePos(new BlockPos(1, 2, 3));
        player.setPos(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    static void wire(GameTestHelper helper) {
        helper.setBlock(SERVER, ModBlocks.SERVER_BLOCK.get());
        helper.setBlock(CABLE, ModBlocks.NETWORK_CABLE.get());
        helper.setBlock(CABLE_2, ModBlocks.NETWORK_CABLE.get());
        helper.setBlock(A, computer());
        helper.setBlock(B, computer());
    }

    static ComputerBlockEntity machine(GameTestHelper helper, BlockPos pos) {
        return (ComputerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    static boolean connected(GameTestHelper helper, BlockPos pos) {
        return state(helper, pos).getValue(ComputerBlock.CONNECTED_TO_SERVER);
    }

    static ComputerReply ask(GameTestHelper helper, FakePlayer player, BlockPos pos, ComputerRequest.Op op,
                                     String argument, String data) {
        return ComputerServer.handle(player, new ComputerRequest(helper.absolutePos(pos), op, argument, data));
    }

    /** The terminal of a player in a computer, opening it if they have none. */
    static Terminal terminal(GameTestHelper helper, FakePlayer player, BlockPos pos) {
        ComputerBlockEntity computer = machine(helper, pos);
        if (computer.kernel().terminals(User.of(player)).isEmpty()) {
            ask(helper, player, pos, ComputerRequest.Op.TERMINAL, "", "");
            pump(helper, pos);
        }
        return computer.kernel().terminals(User.of(player)).getFirst();
    }

    /** Lets the computers work until all of them wait for something. */
    static void pump(GameTestHelper helper, BlockPos pos) {
        Set<BlockPos> positions = new LinkedHashSet<>(List.of(pos, A, B));
        boolean working = true;
        for (int i = 0; i < 500 && working; i++) {
            working = false;
            for (BlockPos each : positions) {
                if (helper.getLevel().getBlockEntity(helper.absolutePos(each)) instanceof ComputerBlockEntity computer) {
                    working |= computer.kernel().run(Limits.COMPUTER_BUDGET) > 0;
                }
            }
        }
    }

    /** Types a line and waits. Returns what it printed, without the line itself and the next prompt. */
    static String run(GameTestHelper helper, FakePlayer player, BlockPos pos, String line) {
        Terminal terminal = terminal(helper, player, pos);
        machine(helper, pos).kernel().clear(terminal);
        ask(helper, player, pos, ComputerRequest.Op.INPUT, Integer.toString(terminal.id()), line);
        pump(helper, pos);
        String screen = terminal.screen();
        int start = screen.indexOf('\n') + 1;
        return screen.substring(start, Math.max(start, screen.lastIndexOf('\n')));
    }

    static void expect(GameTestHelper helper, FakePlayer player, BlockPos pos, String line, String expected) {
        helper.assertValueEqual(run(helper, player, pos, line), expected, line);
    }

    static void expectContains(GameTestHelper helper, FakePlayer player, BlockPos pos, String line, String part) {
        String output = run(helper, player, pos, line);
        helper.assertTrue(output.contains(part), line + " should say '" + part + "' but said: " + output);
    }
}
