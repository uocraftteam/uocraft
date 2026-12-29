package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.block.custom.ServerBlockEntity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps the disks of the computers, and the addresses of the servers, that are now items. The item only carries an id,
 * so the contents are saved with the world and never sent to any client.
 */
public final class DiskShelf extends SavedData {
    /** When there are more, the ones broken longest ago are lost. */
    public static final int MAX_DISKS = 512;

    private record Entry(UUID id, VirtualFileSystem disk) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Entry::id),
                VirtualFileSystem.CODEC.fieldOf("disk").forGetter(Entry::disk)
        ).apply(instance, Entry::new));
    }

    private record Server(UUID id, List<ServerBlockEntity.Lease> leases) {
        static final Codec<Server> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Server::id),
                ServerBlockEntity.Lease.CODEC.listOf().fieldOf("leases").forGetter(Server::leases)
        ).apply(instance, Server::new));
    }

    // "servers" is optional: worlds saved before it existed only have disks
    private static final Codec<DiskShelf> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Entry.CODEC.listOf().fieldOf("disks").forGetter(DiskShelf::entries),
            Server.CODEC.listOf().optionalFieldOf("servers", List.of()).forGetter(DiskShelf::serverEntries)
    ).apply(instance, DiskShelf::new));

    public static final SavedDataType<DiskShelf> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Uocraft.MODID, "disks"), DiskShelf::new, CODEC);

    private final Map<UUID, VirtualFileSystem> disks = new LinkedHashMap<>();

    private final Map<UUID, List<ServerBlockEntity.Lease>> servers = new LinkedHashMap<>();

    private DiskShelf() {
    }

    private DiskShelf(List<Entry> entries, List<Server> savedServers) {
        entries.forEach(entry -> disks.put(entry.id(), entry.disk()));
        savedServers.forEach(server -> servers.put(server.id(), server.leases()));
    }

    private List<Server> serverEntries() {
        return servers.entrySet().stream().map(entry -> new Server(entry.getKey(), entry.getValue())).toList();
    }

    private List<Entry> entries() {
        return disks.entrySet().stream().map(entry -> new Entry(entry.getKey(), entry.getValue())).toList();
    }

    public static DiskShelf get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public void put(UUID id, VirtualFileSystem disk) {
        disks.remove(id);
        disks.put(id, disk);
        forgetOldest(disks, "computer disk");
        setDirty();
    }

    public @Nullable VirtualFileSystem take(UUID id) {
        VirtualFileSystem disk = disks.remove(id);
        if (disk != null) {
            setDirty();
        }
        return disk;
    }

    public void putServer(UUID id, List<ServerBlockEntity.Lease> leases) {
        servers.remove(id);
        servers.put(id, List.copyOf(leases));
        forgetOldest(servers, "server address table");
        setDirty();
    }

    public @Nullable List<ServerBlockEntity.Lease> takeServer(UUID id) {
        List<ServerBlockEntity.Lease> leases = servers.remove(id);
        if (leases != null) {
            setDirty();
        }
        return leases;
    }

    /** The shelf cannot know whether the item still exists, so what it forgets is left in the log. */
    private static <T> void forgetOldest(Map<UUID, T> shelf, String what) {
        var oldest = shelf.keySet().iterator();
        while (shelf.size() > MAX_DISKS) {
            UUID id = oldest.next();
            oldest.remove();
            Uocraft.LOGGER.warn("More than {} shelved: forgetting the {} {}. If its item still exists, it will be blank.",
                    MAX_DISKS, what, id);
        }
    }
}
