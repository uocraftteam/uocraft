package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.os.Host;
import com.github.uocraftteam.uocraft.os.Limits;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The network around a server: which computers have joined and the messages waiting for each of them.
 * Messages are kept here so that they also reach a computer whose chunk is not loaded.
 */
public final class ServerBlockEntity extends DataBlockEntity {
    private record Member(UUID id, BlockPos pos, String host) {
        private static final Codec<Member> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Member::id),
                BlockPos.CODEC.fieldOf("pos").forGetter(Member::pos),
                Codec.STRING.fieldOf("host").forGetter(Member::host)
        ).apply(instance, Member::new));
    }

    private record Queued(UUID to, int port, String from, String text) {
        private static final Codec<Queued> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("to").forGetter(Queued::to),
                Codec.INT.fieldOf("port").forGetter(Queued::port),
                Codec.STRING.fieldOf("from").forGetter(Queued::from),
                Codec.STRING.fieldOf("text").forGetter(Queued::text)
        ).apply(instance, Queued::new));
    }

    private record Stored(String name, UUID owner, String author, int version, String description, String script) {
        private static final Codec<Stored> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("name").forGetter(Stored::name),
                UUIDUtil.CODEC.fieldOf("owner").forGetter(Stored::owner),
                Codec.STRING.fieldOf("author").forGetter(Stored::author),
                Codec.INT.fieldOf("version").forGetter(Stored::version),
                Codec.STRING.fieldOf("description").forGetter(Stored::description),
                Codec.STRING.fieldOf("script").forGetter(Stored::script)
        ).apply(instance, Stored::new));
    }

    /** The library of programs, by name. */
    private final Map<String, Stored> packages = new TreeMap<>();
    private final Map<UUID, Member> members = new LinkedHashMap<>();
    private final Map<UUID, Map<Integer, Deque<Queued>>> queues = new LinkedHashMap<>();

    public ServerBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.SERVER_BLOCK_ENTITY.get(), pos, blockState);
    }

    /**
     * Adds a computer, or updates it.
     *
     * @return the name it gets in this network, which differs from the wanted one if that was taken,
     * or null if the server is full
     */
    public @Nullable String join(UUID id, BlockPos pos, String wanted) {
        Member old = members.get(id);
        if (old != null && old.pos.equals(pos) && old.host.equals(wanted)) {
            return wanted;
        }
        if (old == null && members.size() >= Limits.MAX_COMPUTERS_PER_SERVER) {
            prune();
            if (members.size() >= Limits.MAX_COMPUTERS_PER_SERVER) {
                return null;
            }
        }
        String host = wanted;
        for (int i = 2; taken(id, host); i++) {
            host = wanted + "-" + i;
        }
        members.put(id, new Member(id, pos.immutable(), host));
        setChanged();
        return host;
    }

    private boolean taken(UUID self, String host) {
        return host.equals("all") || members.values().stream()
                .anyMatch(member -> !member.id.equals(self) && member.host.equals(host));
    }

    public void leave(UUID id) {
        if (members.remove(id) != null) {
            queues.remove(id);
            setChanged();
        }
    }

    /** Forgets computers that are gone or moved to another server. Unloaded ones are left alone. */
    private void prune() {
        if (level == null) {
            return;
        }
        List<UUID> gone = members.values().stream()
                .filter(member -> level.isLoaded(member.pos))
                .filter(member -> !(level.getBlockEntity(member.pos) instanceof ComputerBlockEntity computer
                        && computer.isJoined(member.id, worldPosition)))
                .map(Member::id)
                .toList();
        gone.forEach(this::leave);
    }

    public List<String> peers(UUID self) {
        prune();
        return members.values().stream().filter(member -> !member.id.equals(self)).map(Member::host).sorted().toList();
    }

    /** @return an error message, or null if it was delivered to the queue */
    public @Nullable String send(UUID from, String target, int port, String text) {
        prune();
        Member sender = members.get(from);
        if (sender == null) {
            return "Network is unreachable";
        }
        if (target.equals("all")) {
            // Whoever has a full queue misses it
            members.values().stream()
                    .filter(member -> !member.id.equals(from))
                    .forEach(member -> enqueue(new Queued(member.id, port, sender.host, text)));
            return null;
        }
        Member recipient = members.values().stream().filter(member -> member.host.equals(target)).findFirst().orElse(null);
        if (recipient == null) {
            return target + ": Unknown host";
        }
        return enqueue(new Queued(recipient.id, port, sender.host, text)) ? null : target + ": Queue full";
    }

    private boolean enqueue(Queued message) {
        Map<Integer, Deque<Queued>> ports = queues.computeIfAbsent(message.to, id -> new LinkedHashMap<>());
        Deque<Queued> queue = ports.get(message.port);
        if (queue == null) {
            if (ports.size() >= Limits.MAX_PORTS) {
                return false;
            }
            queue = new ArrayDeque<>();
            ports.put(message.port, queue);
        }
        if (queue.size() >= Limits.MAX_QUEUE) {
            return false;
        }
        queue.add(message);
        setChanged();
        return true;
    }

    public Host.@Nullable Message receive(UUID id, int port) {
        Map<Integer, Deque<Queued>> ports = queues.get(id);
        Deque<Queued> queue = ports == null ? null : ports.get(port);
        if (queue == null) {
            return null;
        }
        Queued message = queue.poll();
        if (queue.isEmpty()) {
            ports.remove(port);
        }
        setChanged();
        return message == null ? null : new Host.Message(message.from, message.text);
    }

    public List<Host.Package> packages(UUID asking) {
        return packages.values().stream()
                .map(program -> new Host.Package(program.name, program.author, program.version, program.description,
                        program.script, program.owner.equals(asking)))
                .toList();
    }

    /** Callers check the name, the description and the script. @return an error message, or null */
    public @Nullable String publish(UUID owner, String author, String name, String description, String script) {
        Stored old = packages.get(name);
        if (old != null && !old.owner.equals(owner)) {
            return name + ": only its author (" + old.author + ") can change it";
        }
        if (old == null && packages.size() >= Limits.MAX_PACKAGES) {
            return "the library is full";
        }
        if (old == null && packages.values().stream().filter(program -> program.owner.equals(owner)).count()
                >= Limits.MAX_PACKAGES_PER_AUTHOR) {
            return "you already have " + Limits.MAX_PACKAGES_PER_AUTHOR + " programs here";
        }
        packages.put(name, new Stored(name, owner, author, old == null ? 1 : old.version + 1, description, script));
        setChanged();
        return null;
    }

    public @Nullable String unpublish(UUID owner, String name) {
        Stored old = packages.get(name);
        if (old == null) {
            return name + ": no such program";
        }
        if (!old.owner.equals(owner)) {
            return name + ": only its author (" + old.author + ") can remove it";
        }
        packages.remove(name);
        setChanged();
        return null;
    }

    @Override
    protected boolean hasData() {
        return !packages.isEmpty() || !queues.isEmpty();
    }

    @Override
    protected void forgetPlace(CompoundTag data) {
        data.remove("members");
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level == null) {
            return;
        }
        for (Member member : members.values()) {
            if (level.isLoaded(member.pos) && level.getBlockEntity(member.pos) instanceof ComputerBlockEntity computer) {
                computer.serverRemoved(pos);
            }
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("uuid", UUIDUtil.CODEC, id);
        output.store("packages", Stored.CODEC.listOf(), List.copyOf(packages.values()));
        output.store("members", Member.CODEC.listOf(), List.copyOf(members.values()));
        List<Queued> messages = new ArrayList<>();
        queues.values().forEach(ports -> ports.values().forEach(messages::addAll));
        output.store("messages", Queued.CODEC.listOf(), messages);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        members.clear();
        queues.clear();
        packages.clear();
        id = input.read("uuid", UUIDUtil.CODEC).orElse(id);
        input.read("packages", Stored.CODEC.listOf()).orElse(List.of())
                .forEach(program -> packages.put(program.name, program));
        input.read("members", Member.CODEC.listOf()).orElse(List.of()).forEach(member -> members.put(member.id, member));
        input.read("messages", Queued.CODEC.listOf()).orElse(List.of()).forEach(this::enqueue);
    }
}
