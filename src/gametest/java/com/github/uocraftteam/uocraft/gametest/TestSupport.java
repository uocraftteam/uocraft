package com.github.uocraftteam.uocraft.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.UUID;

/** Helpers that act like a real player, so tests go through the same code as a click in game. */
final class TestSupport {
    /** Where tests put their block, relative to the test area. It stands on a stone block. */
    static final BlockPos POS = new BlockPos(1, 2, 1);

    private TestSupport() {
    }

    /** A player standing south of {@link #POS} and looking north. */
    static FakePlayer player(GameTestHelper helper, GameType gameType) {
        helper.setBlock(POS.below(), Blocks.STONE);
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "uocraft-test"));
        BlockPos stand = helper.absolutePos(POS.south(2));
        player.setPos(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        player.setYRot(180.0F);
        player.setGameMode(gameType);
        return player;
    }

    static void hold(FakePlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    }

    /** Right clicks the block at {@code pos} with whatever the player is holding. */
    static InteractionResult use(GameTestHelper helper, FakePlayer player, BlockPos pos) {
        BlockPos absolute = helper.absolutePos(pos);
        return player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absolute), Direction.SOUTH, absolute, false));
    }

    /** Places the held block item on the floor under {@link #POS}. */
    static void placeHeld(GameTestHelper helper, FakePlayer player) {
        placeHeldOn(helper, player, POS.below());
    }

    /** Places the held block item on top of the block at {@code pos}. */
    static void placeHeldOn(GameTestHelper helper, FakePlayer player, BlockPos pos) {
        BlockPos floor = helper.absolutePos(pos);
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
    }

    static void breakBlock(GameTestHelper helper, FakePlayer player, BlockPos pos) {
        player.gameMode.destroyBlock(helper.absolutePos(pos));
    }

    static BlockState state(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getBlockState(helper.absolutePos(pos));
    }

    static boolean isBlock(GameTestHelper helper, BlockPos pos, Block block) {
        return state(helper, pos).is(block);
    }

    /** How many items of a kind are lying around {@link #POS}. */
    static int dropped(GameTestHelper helper, Item item) {
        return helper.getLevel()
                .getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(POS)).inflate(4))
                .stream()
                .map(ItemEntity::getItem)
                .filter(stack -> stack.is(item))
                .mapToInt(ItemStack::getCount)
                .sum();
    }

    static void clearDrops(GameTestHelper helper) {
        helper.getLevel()
                .getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(POS)).inflate(4))
                .forEach(ItemEntity::discard);
    }
}
