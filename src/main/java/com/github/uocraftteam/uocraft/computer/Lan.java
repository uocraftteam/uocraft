package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.block.custom.ServerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The simulated local network as seen right now from one computer. With more than one server, the one with the lowest
 * position is in charge: it is the one that gives the addresses.
 */
public final class Lan {
    public static final String PREFIX = "10.0.0.";
    public static final String GATEWAY_IP = PREFIX + 1;
    public static final String GATEWAY_NAME = "gateway";

    /** A machine of the network. A computer that is off (broken, unwired or in an unloaded chunk) has no computer. */
    public record Host(String name, int address, @Nullable ComputerBlockEntity computer) {
        public String ip() {
            return PREFIX + address;
        }

        public boolean isGateway() {
            return address == 1;
        }

        public boolean up() {
            return computer != null || isGateway();
        }
    }

    private final ComputerBlockEntity local;
    private final List<Host> hosts = new ArrayList<>();
    private @Nullable ServerBlockEntity server;
    private int blocks;

    private Lan(ComputerBlockEntity local) {
        this.local = local;
    }

    public static Lan from(ServerLevel level, ComputerBlockEntity local) {
        Lan lan = new Lan(local);
        BlockPos origin = local.getBlockPos();
        NetworkGraph graph = NetworkGraph.of(level, origin);
        lan.blocks = graph.blocks();
        // The chunks are checked because one may have been unloaded since the network was looked at
        if (!graph.online() || !level.hasChunkAt(graph.servers().getFirst())
                || !(level.getBlockEntity(graph.servers().getFirst()) instanceof ServerBlockEntity server)) {
            return lan;
        }

        lan.server = server;
        List<ComputerBlockEntity> computers = new ArrayList<>();
        Set<UUID> present = new HashSet<>();
        for (BlockPos pos : graph.computers()) {
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof ComputerBlockEntity computer) {
                if (!present.add(computer.diskId())) {
                    computer.newDiskId(); // A copy made in creative mode
                    present.add(computer.diskId());
                }
                computers.add(computer);
            }
        }

        lan.hosts.add(new Host(GATEWAY_NAME, 1, null));
        for (ComputerBlockEntity computer : computers) {
            ServerBlockEntity.Lease lease = server.lease(computer.diskId(), computer.hostname(), present);
            if (lease != null) {
                computer.setLeaseServer(server.getBlockPos());
                lan.hosts.add(new Host(lease.name(), lease.address(), computer));
            }
        }
        server.leases().forEach((disk, lease) -> {
            if (!present.contains(disk)) {
                lan.hosts.add(new Host(lease.name(), lease.address(), null));
            }
        });
        // Computers that are up go first, so that they win if a name is repeated
        lan.hosts.sort(Comparator.comparing((Host host) -> !host.up()).thenComparingInt(Host::address));
        return lan;
    }

    public List<Host> hosts() {
        return hosts;
    }

    public ComputerBlockEntity local() {
        return local;
    }

    /** The server in charge, or null without network. */
    public @Nullable ServerBlockEntity server() {
        return online() ? server : null;
    }

    /** Cables, tables and machines wired together. */
    public int blocks() {
        return blocks;
    }

    /** The computers that are up. */
    public List<ComputerBlockEntity> computers() {
        return hosts.stream().map(Host::computer).filter(java.util.Objects::nonNull).toList();
    }

    public boolean online() {
        return hostOf(local) != null;
    }

    public @Nullable Host hostOf(ComputerBlockEntity computer) {
        return hosts.stream().filter(host -> host.computer() == computer).findFirst().orElse(null);
    }

    public Optional<Host> byDisk(UUID disk) {
        return hosts.stream().filter(host -> host.computer() != null && host.computer().diskId().equals(disk)).findFirst();
    }

    /** By name or address. */
    public Optional<Host> find(String name) {
        String wanted = name.toLowerCase(java.util.Locale.ROOT);
        return hosts.stream().filter(host -> host.name().equals(wanted) || host.ip().equals(wanted)).findFirst();
    }
}
