package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.CoffeeMachineBlock;
import com.github.uocraftteam.uocraft.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.List;

import static com.github.uocraftteam.uocraft.gametest.TestSupport.*;

final class CoffeeMachineTests {
    private static final BlockPos LOWER = POS;
    private static final BlockPos UPPER = POS.above();

    private CoffeeMachineTests() {
    }

    static void addTests() {
        ModGameTests.add("coffee_machine/dispenses_from_both_halves", CoffeeMachineTests::dispensesFromBothHalves);
        ModGameTests.add("coffee_machine/refills_one_coffee_per_16_beans", CoffeeMachineTests::refills);
        ModGameTests.add("coffee_machine/refills_for_free_in_creative", CoffeeMachineTests::creativeRefill);
        ModGameTests.add("coffee_machine/drops_nothing_when_broken", CoffeeMachineTests::dropsNothing);
    }

    private static void place(GameTestHelper helper, FakePlayer player) {
        hold(player, new ItemStack(ModBlocks.COFFEE_MACHINE.get()));
        placeHeld(helper, player);
        hold(player, ItemStack.EMPTY);
        helper.assertTrue(isBlock(helper, LOWER, ModBlocks.COFFEE_MACHINE.get())
                && isBlock(helper, UPPER, ModBlocks.COFFEE_MACHINE.get()), "both halves should be placed");
    }

    private static int coffees(GameTestHelper helper) {
        return state(helper, UPPER).getValue(CoffeeMachineBlock.COFFEES_REMAINING);
    }

    private static void dispensesFromBothHalves(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        place(helper, player);
        helper.assertValueEqual(coffees(helper), CoffeeMachineBlock.MAX_COFFEES, "coffees of a new machine");

        for (int i = 0; i < CoffeeMachineBlock.MAX_COFFEES; i++) {
            use(helper, player, i % 2 == 0 ? LOWER : UPPER);
        }
        helper.assertValueEqual(dropped(helper, ModItems.COFFEE.get()), CoffeeMachineBlock.MAX_COFFEES, "coffees served");
        helper.assertValueEqual(coffees(helper), 0, "coffees left");

        for (BlockPos half : List.of(LOWER, UPPER)) {
            helper.assertTrue(!use(helper, player, half).consumesAction(), "an empty machine should ignore the click");
        }
        helper.assertValueEqual(dropped(helper, ModItems.COFFEE.get()), CoffeeMachineBlock.MAX_COFFEES, "coffees served when empty");
        helper.succeed();
    }

    private static void refills(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        place(helper, player);
        for (int i = 0; i < CoffeeMachineBlock.MAX_COFFEES; i++) {
            use(helper, player, LOWER);
        }

        hold(player, new ItemStack(Items.COCOA_BEANS, CoffeeMachineBlock.BEANS_PER_COFFEE - 1));
        use(helper, player, LOWER);
        helper.assertValueEqual(coffees(helper), 0, "coffees with too few beans");
        helper.assertValueEqual(player.getMainHandItem().getCount(), CoffeeMachineBlock.BEANS_PER_COFFEE - 1, "beans kept");

        hold(player, new ItemStack(Items.COCOA_BEANS, 64));
        use(helper, player, LOWER);
        use(helper, player, UPPER);
        helper.assertValueEqual(coffees(helper), 2, "coffees after two refills");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 64 - 2 * CoffeeMachineBlock.BEANS_PER_COFFEE, "beans after two refills");

        for (int i = 2; i < CoffeeMachineBlock.MAX_COFFEES; i++) {
            hold(player, new ItemStack(Items.COCOA_BEANS, 64));
            use(helper, player, UPPER);
        }
        hold(player, new ItemStack(Items.COCOA_BEANS, 64));
        helper.assertTrue(use(helper, player, UPPER) == InteractionResult.CONSUME, "a full machine should keep the click");
        helper.assertValueEqual(coffees(helper), CoffeeMachineBlock.MAX_COFFEES, "coffees of a full machine");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 64, "beans taken by a full machine");
        helper.succeed();
    }

    private static void creativeRefill(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.CREATIVE);
        place(helper, player);
        use(helper, player, LOWER);
        hold(player, new ItemStack(Items.COCOA_BEANS, 1));
        use(helper, player, LOWER);
        helper.assertValueEqual(coffees(helper), CoffeeMachineBlock.MAX_COFFEES, "coffees");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "beans");
        helper.succeed();
    }

    private static void dropsNothing(GameTestHelper helper) {
        for (GameType gameType : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
            for (BlockPos half : List.of(LOWER, UPPER)) {
                FakePlayer player = player(helper, gameType);
                place(helper, player);
                clearDrops(helper);
                hold(player, new ItemStack(Items.IRON_PICKAXE));
                breakBlock(helper, player, half);

                helper.assertTrue(state(helper, LOWER).isAir() && state(helper, UPPER).isAir(), "both halves should disappear");
                helper.assertValueEqual(dropped(helper, ModBlocks.COFFEE_MACHINE.get().asItem()), 0, "machines dropped");
            }
        }
        helper.succeed();
    }
}
