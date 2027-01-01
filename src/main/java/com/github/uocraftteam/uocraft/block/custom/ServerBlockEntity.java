package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.computer.Mailboxes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gives the computers of its network their addresses, and remembers them so they do not change. It also keeps the mail
 * of the players.
 */
public final class ServerBlockEntity extends BlockEntity {
    /** 10.0.0.1 is the server itself. */
    public static final int FIRST_ADDRESS = 2;
    public static final int LAST_ADDRESS = 254;

    /** The address of a computer and the last name it had, to still know it when it is off. */
    public record Lease(UUID disk, int address, String name) {
        static final Codec<Lease> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("disk").forGetter(Lease::disk),
                Codec.intRange(FIRST_ADDRESS, LAST_ADDRESS).fieldOf("address").forGetter(Lease::address),
                Codec.STRING.fieldOf("name").forGetter(Lease::name)
        ).apply(instance, Lease::new));
    }

    private final Map<UUID, Lease> leases = new LinkedHashMap<>();
    private final Mailboxes mailboxes = new Mailboxes(this::setChanged);

    public ServerBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.SERVER_BLOCK_ENTITY.get(), pos, blockState);
    }

    public Mailboxes mailboxes() {
        return mailboxes;
    }

    public Map<UUID, Lease> leases() {
        return Collections.unmodifiableMap(leases);
    }

    /**
     * The address of a computer, which gets one now if it had none. If all of them are taken, one of a computer that
     * is not in {@code present} is reused; returns null if there is none.
     */
    public @Nullable Lease lease(UUID disk, String name, Set<UUID> present) {
        Lease lease = leases.get(disk);
        if (lease == null) {
            int address = freeAddress();
            if (address < 0) {
                UUID absent = leases.keySet().stream().filter(id -> !present.contains(id)).findFirst().orElse(null);
                if (absent == null) {
                    return null;
                }
                address = leases.remove(absent).address();
            }
            lease = new Lease(disk, address, name);
        } else if (lease.name().equals(name)) {
            return lease;
        } else {
            lease = new Lease(disk, lease.address(), name);
        }
        leases.put(disk, lease);
        setChanged();
        return lease;
    }

    public void release(UUID disk) {
        if (leases.remove(disk) != null) {
            setChanged();
        }
    }

    private int freeAddress() {
        boolean[] used = new boolean[LAST_ADDRESS + 1];
        leases.values().forEach(lease -> used[lease.address()] = true);
        for (int address = FIRST_ADDRESS; address <= LAST_ADDRESS; address++) {
            if (!used[address]) {
                return address;
            }
        }
        return -1;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        var list = output.list("leases", Lease.CODEC);
        leases.values().forEach(list::add);
        var accounts = output.list("accounts", Mailboxes.Account.CODEC);
        mailboxes.accounts().forEach(accounts::add);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        leases.clear();
        input.listOrEmpty("leases", Lease.CODEC).forEach(lease -> leases.put(lease.disk(), lease));
        mailboxes.load(input.listOrEmpty("accounts", Mailboxes.Account.CODEC));
    }
}
