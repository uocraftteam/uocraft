package com.github.uocraftteam.uocraft.item;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.os.Limits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Connects a computer to a server without cables: use it on the server, then on each computer.
 * Using it again on a linked computer unlinks it.
 */
public final class NetworkCardItem extends Item {
    public NetworkCardItem(Properties properties) {
        super(properties);
    }

    private static void tell(Player player, String key, Object... arguments) {
        player.sendOverlayMessage(Component.translatable("item.uocraft.network_card." + key, arguments));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        boolean server = level.getBlockState(pos).is(ModBlocks.SERVER_BLOCK);
        boolean computer = level.getBlockState(pos).is(ModBlocks.COMPUTER);
        Player player = context.getPlayer();
        if (!server && !computer || player == null) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        ItemStack stack = context.getItemInHand();
        if (server) {
            stack.set(ModDataComponents.LINKED_SERVER.get(), GlobalPos.of(level.dimension(), pos.immutable()));
            tell(player, "memorized", pos.getX(), pos.getY(), pos.getZ());
        } else if (level.getBlockEntity(pos) instanceof ComputerBlockEntity entity) {
            link(level, pos, player, stack.get(ModDataComponents.LINKED_SERVER.get()), entity);
        }
        return InteractionResult.SUCCESS;
    }

    private static void link(Level level, BlockPos pos, Player player, GlobalPos server, ComputerBlockEntity computer) {
        if (server == null) {
            tell(player, "empty");
        } else if (!server.dimension().equals(level.dimension())
                || pos.distSqr(server.pos()) > (double) Limits.CARD_RANGE * Limits.CARD_RANGE) {
            tell(player, "too_far", Limits.CARD_RANGE);
        } else if (server.pos().equals(computer.link())) {
            computer.setLink(null);
            tell(player, "unlinked");
        } else if (!level.isLoaded(server.pos()) || !level.getBlockState(server.pos()).is(ModBlocks.SERVER_BLOCK)) {
            tell(player, "gone");
        } else {
            computer.setLink(server.pos());
            tell(player, "linked");
        }
    }

    /** Sneaking and using it in the air forgets the server. */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isSecondaryUseActive() || !stack.has(ModDataComponents.LINKED_SERVER.get())) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            stack.remove(ModDataComponents.LINKED_SERVER.get());
            tell(player, "forgotten");
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        GlobalPos server = stack.get(ModDataComponents.LINKED_SERVER.get());
        builder.accept(server == null
                ? Component.translatable("item.uocraft.network_card.tooltip_empty")
                : Component.translatable("item.uocraft.network_card.tooltip", server.pos().getX(), server.pos().getY(), server.pos().getZ()));
    }
}
