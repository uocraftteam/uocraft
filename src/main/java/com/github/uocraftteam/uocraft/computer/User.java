package com.github.uocraftteam.uocraft.computer;

import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Who a process belongs to.
 *
 * @param id     the player, or null for the system of a computer that nobody placed
 * @param remote they came in through the network, instead of sitting at the computer
 */
public record User(@Nullable UUID id, String name, boolean remote) {
    public static final User ROOT = new User(null, "root", false);

    public static User of(Player player) {
        return new User(player.getUUID(), player.getGameProfile().name(), false);
    }

    public User from(boolean network) {
        return new User(id, name, network);
    }

    public boolean is(User other) {
        return id == null ? other.id == null : id.equals(other.id);
    }
}
