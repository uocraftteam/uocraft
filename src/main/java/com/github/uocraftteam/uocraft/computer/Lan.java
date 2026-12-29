package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import com.github.uocraftteam.uocraft.block.custom.NetworkCableBlock;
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
    private @Nullable ServerLevel level;
    private @Nullable BlockPos server;
    private final List<Host> hosts = new ArrayList<>();

    private Lan(ComputerBlockEntity local) {
        this.local = local;
    }

    public static Lan from(ServerLevel level, ComputerBlockEntity local) {
        Lan lan = new Lan(local);
        BlockPos origin = local.getBlockPos();
        NetworkGraph graph = NetworkGraph.scan(level, origin);
        graph.apply(level);
        if (!graph.online() || !(level.getBlockEntity(graph.servers().getFirst()) instanceof ServerBlockEntity server)) {
            return lan;
        }
        lan.level = level;
        lan.server = server.getBlockPos();

        List<ComputerBlockEntity> computers = new ArrayList<>();
        Set<UUID> present = new HashSet<>();
        for (BlockPos pos : graph.computers()) {
            if (level.getBlockEntity(pos) instanceof ComputerBlockEntity computer) {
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
        lan.makeNamesUnique();
        return lan;
    }

    /** Two disks can be named the same by writing /etc/hostname: the later ones get a number. */
    private void makeNamesUnique() {
        Set<String> taken = new HashSet<>();
        for (int i = 0; i < hosts.size(); i++) {
            Host host = hosts.get(i);
            String name = host.name();
            for (int copy = 2; !taken.add(name); copy++) {
                name = host.name() + "-" + copy;
            }
            hosts.set(i, new Host(name, host.address(), host.computer()));
        }
    }

    /** Shows the traffic between a computer and another machine on the cables, and returns the blocks it goes through. */
    public List<BlockPos> traffic(ComputerBlockEntity from, Host to) {
        BlockPos end = to.computer() != null ? to.computer().getBlockPos() : to.isGateway() ? server : null;
        if (level == null || end == null || end.equals(from.getBlockPos())) {
            return List.of();
        }
        List<BlockPos> path = NetworkGraph.path(level, from.getBlockPos(), end);
        Traffic.show(level, path);
        return path;
    }

    /** How many blocks of a path are cables. */
    public int cables(List<BlockPos> path) {
        return level == null ? 0 : (int) path.stream()
                .filter(pos -> level.getBlockState(pos).getBlock() instanceof NetworkCableBlock).count();
    }

    public List<Host> hosts() {
        return hosts;
    }

    public ComputerBlockEntity local() {
        return local;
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
