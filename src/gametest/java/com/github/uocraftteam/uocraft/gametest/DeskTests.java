package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.block.custom.TableBlock;
import com.github.uocraftteam.uocraft.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;

import static com.github.uocraftteam.uocraft.gametest.TestSupport.*;

/** Tables and computers working together. */
final class DeskTests {
    private DeskTests() {
    }

    static void addTests() {
        ModGameTests.add("desk/tables_join_into_a_bench", DeskTests::join);
        ModGameTests.add("desk/server_at_the_end_connects_the_row", DeskTests::network);
        ModGameTests.add("desk/computer_falls_off_with_its_table", DeskTests::fall);
        ModGameTests.add("desk/bare_computer_stays_visible_on_a_table", DeskTests::bare);
    }

    private static void placeTable(GameTestHelper helper, FakePlayer player, BlockPos pos) {
        helper.setBlock(pos.below(), Blocks.STONE);
        helper.setBlock(pos, ModBlocks.GREEN_SEMINAR_TABLE.get());
    }

    /** Places a computer on the table at {@link TestSupport#POS} as a player would. */
    private static void placeComputer(GameTestHelper helper, FakePlayer player) {
        hold(player, new ItemStack(ModBlocks.COMPUTER.get()));
        placeHeldOn(helper, player, POS);
        hold(player, ItemStack.EMPTY);
    }

    private static boolean connected(GameTestHelper helper, BlockPos pos) {
        return state(helper, pos).getValue(ComputerBlock.CONNECTED_TO_SERVER);
    }

    private static void join(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        for (int i = 0; i < 3; i++) {
            placeTable(helper, player, POS.east(i));
        }
        var middle = state(helper, POS.east());
        helper.assertTrue(middle.getValue(TableBlock.JOINED_CW) && middle.getValue(TableBlock.JOINED_CCW), "middle table joined on both sides");
        var end = state(helper, POS);
        helper.assertTrue(end.getValue(TableBlock.JOINED_CW) != end.getValue(TableBlock.JOINED_CCW), "end table joined on one side");

        helper.setBlock(POS.east(), Blocks.AIR);
        end = state(helper, POS);
        helper.assertTrue(!end.getValue(TableBlock.JOINED_CW) && !end.getValue(TableBlock.JOINED_CCW), "table alone again");
        helper.succeed();
    }

    private static void network(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        for (int i = 0; i < 3; i++) {
            placeTable(helper, player, POS.east(i));
        }
        placeComputer(helper, player);
        helper.assertTrue(state(helper, POS.above()).getValue(ComputerBlock.ON_TABLE), "computer on the table");
        helper.setBlock(POS.east(3), ModBlocks.SERVER_BLOCK.get());

        helper.runAfterDelay(4, () -> {
            helper.assertTrue(connected(helper, POS.above()), "connected through the row");
            helper.setBlock(POS.east(), Blocks.AIR); // Cuts the row
        });
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(!connected(helper, POS.above()), "disconnected once the row is cut");
            helper.setBlock(POS.east(), ModBlocks.GREEN_SEMINAR_TABLE.get());
        });
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(connected(helper, POS.above()), "connected again");
            helper.setBlock(POS.east(3), Blocks.AIR);
        });
        helper.runAfterDelay(16, () -> {
            helper.assertTrue(!connected(helper, POS.above()), "disconnected without server");
            helper.succeed();
        });
    }

    private static void bare(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        placeTable(helper, player, POS);
        placeComputer(helper, player);
        BlockPos absolute = helper.absolutePos(POS.above());
        double height = state(helper, POS.above()).getShape(helper.getLevel(), absolute).max(Direction.Axis.Y);
        helper.assertTrue(height > 0.5, "the tower should stand on the table");
        helper.succeed();
    }

    private static void fall(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        placeTable(helper, player, POS);
        placeComputer(helper, player);
        hold(player, new ItemStack(ModItems.KEYBOARD.get()));
        use(helper, player, POS.above());
        helper.setBlock(POS, Blocks.AIR);

        helper.runAfterDelay(4, () -> {
            helper.assertTrue(state(helper, POS.above()).isAir(), "computer gone");
            helper.assertValueEqual(dropped(helper, ModBlocks.COMPUTER.get().asItem()), 1, "computers dropped");
            helper.assertValueEqual(dropped(helper, ModItems.KEYBOARD.get()), 1, "keyboards dropped");
            helper.succeed();
        });
    }
}
