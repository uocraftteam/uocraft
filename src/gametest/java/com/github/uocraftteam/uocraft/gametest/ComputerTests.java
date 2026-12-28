package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.item.ModItems;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.List;

import static com.github.uocraftteam.uocraft.gametest.TestSupport.*;

final class ComputerTests {
    private ComputerTests() {
    }

    static void addTests() {
        ModGameTests.add("computer/accessories_can_be_added", ComputerTests::addAccessories);
        ModGameTests.add("computer/accessories_can_be_removed", ComputerTests::removeAccessories);
        ModGameTests.add("computer/turns_on_instead_of_coming_apart", ComputerTests::turnsOn);
        ModGameTests.add("computer/drops_its_accessories_when_broken", ComputerTests::breaking);
        ModGameTests.add("computer/connects_to_a_server_placed_behind", ComputerTests::serverPlacedAfter);
        ModGameTests.add("computer/connects_when_placed_in_front_of_a_server", ComputerTests::serverPlacedBefore);
    }

    private static List<Item> accessoryItems() {
        return List.of(ModItems.KEYBOARD.get(), ModItems.MOUSE.get(), ModItems.MONITOR.get());
    }

    private static FakePlayer placeWithAccessories(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        hold(player, new ItemStack(ModBlocks.COMPUTER.get()));
        placeHeld(helper, player);
        for (Item accessory : accessoryItems()) {
            hold(player, new ItemStack(accessory));
            use(helper, player, POS);
            helper.assertTrue(player.getMainHandItem().isEmpty(), "the accessory should be used up");
        }
        hold(player, ItemStack.EMPTY);
        return player;
    }

    private static int installed(GameTestHelper helper) {
        var state = state(helper, POS);
        return (state.getValue(ComputerBlock.KEYBOARD) ? 1 : 0)
                + (state.getValue(ComputerBlock.MOUSE) ? 1 : 0)
                + (state.getValue(ComputerBlock.MONITOR) ? 1 : 0);
    }

    private static void addAccessories(GameTestHelper helper) {
        placeWithAccessories(helper);
        helper.assertValueEqual(installed(helper), 3, "accessories installed");
        helper.succeed();
    }

    private static void removeAccessories(GameTestHelper helper) {
        FakePlayer player = placeWithAccessories(helper);
        hold(player, new ItemStack(Items.STICK));
        use(helper, player, POS);
        helper.assertValueEqual(installed(helper), 3, "accessories left after clicking with another item");
        hold(player, ItemStack.EMPTY);

        player.setShiftKeyDown(true); // A complete computer only comes apart while sneaking
        for (int i = 0; i < 3; i++) {
            use(helper, player, POS);
        }
        helper.assertValueEqual(installed(helper), 0, "accessories left");
        helper.assertTrue(!use(helper, player, POS).consumesAction(), "a bare computer should ignore an empty hand");
        for (Item accessory : accessoryItems()) {
            helper.assertValueEqual(dropped(helper, accessory), 1, "accessory given back");
        }
        helper.succeed();
    }

    private static void turnsOn(GameTestHelper helper) {
        FakePlayer player = placeWithAccessories(helper);
        helper.assertTrue(use(helper, player, POS).consumesAction(), "should turn on");
        hold(player, new ItemStack(Items.STICK));
        helper.assertTrue(use(helper, player, POS).consumesAction(), "should turn on with anything in the hand");
        helper.assertValueEqual(installed(helper), 3, "accessories left");
        for (Item accessory : accessoryItems()) {
            helper.assertValueEqual(dropped(helper, accessory), 0, "accessory given back");
        }
        helper.succeed();
    }

    private static void breaking(GameTestHelper helper) {
        FakePlayer player = placeWithAccessories(helper);
        breakBlock(helper, player, POS);
        for (Item accessory : accessoryItems()) {
            helper.assertValueEqual(dropped(helper, accessory), 1, "accessory dropped");
        }
        helper.assertValueEqual(dropped(helper, ModBlocks.COMPUTER.get().asItem()), 1, "computers dropped");
        helper.succeed();
    }

    // A computer placed by the test player faces south, so "behind" is north
    private static void serverPlacedAfter(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        hold(player, new ItemStack(ModBlocks.COMPUTER.get()));
        placeHeld(helper, player);
        helper.setBlock(POS.north(), ModBlocks.SERVER_BLOCK.get());
        helper.assertTrue(state(helper, POS).getValue(ComputerBlock.CONNECTED_TO_SERVER), "should connect");

        helper.setBlock(POS.north(), Blocks.AIR);
        helper.assertTrue(!state(helper, POS).getValue(ComputerBlock.CONNECTED_TO_SERVER), "should disconnect");
        helper.succeed();
    }

    private static void serverPlacedBefore(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        helper.setBlock(POS.north(), ModBlocks.SERVER_BLOCK.get());
        hold(player, new ItemStack(ModBlocks.COMPUTER.get()));
        placeHeld(helper, player);
        helper.assertTrue(state(helper, POS).getValue(ComputerBlock.CONNECTED_TO_SERVER), "should connect when placed");
        helper.succeed();
    }
}
