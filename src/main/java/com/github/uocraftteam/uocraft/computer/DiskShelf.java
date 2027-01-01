package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.Uocraft;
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
 * Keeps the disks of the computers that are now items. The item only carries the id of its disk, so the contents are
 * saved with the world and never sent to any client.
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

    private static final Codec<DiskShelf> CODEC = Entry.CODEC.listOf().fieldOf("disks")
            .xmap(DiskShelf::new, DiskShelf::entries)
            .codec();

    public static final SavedDataType<DiskShelf> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Uocraft.MODID, "disks"), DiskShelf::new, CODEC);

    private final Map<UUID, VirtualFileSystem> disks = new LinkedHashMap<>();

    private DiskShelf() {
    }

    private DiskShelf(List<Entry> entries) {
        entries.forEach(entry -> disks.put(entry.id(), entry.disk()));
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
        var oldest = disks.keySet().iterator();
        while (disks.size() > MAX_DISKS) {
            oldest.next();
            oldest.remove();
        }
        setDirty();
    }

    public @Nullable VirtualFileSystem take(UUID id) {
        VirtualFileSystem disk = disks.remove(id);
        if (disk != null) {
            setDirty();
        }
        return disk;
    }
}
