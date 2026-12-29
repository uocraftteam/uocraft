package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.os.Limits;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The data of computers and servers that are not placed, kept in the world until they are placed again. */
public final class DiskStore extends SavedData {
    private static final Logger LOGGER = LoggerFactory.getLogger(DiskStore.class);

    private record Disk(UUID id, CompoundTag data) {
        private static final Codec<Disk> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Disk::id),
                CompoundTag.CODEC.fieldOf("data").forGetter(Disk::data)
        ).apply(instance, Disk::new));
    }

    private static final Codec<DiskStore> CODEC = Disk.CODEC.listOf().xmap(DiskStore::new,
            store -> store.disks.entrySet().stream().map(entry -> new Disk(entry.getKey(), entry.getValue())).toList());
    private static final SavedDataType<DiskStore> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Uocraft.MODID, "disks"), () -> new DiskStore(List.of()), CODEC);

    /** Oldest first. */
    private final Map<UUID, CompoundTag> disks = new LinkedHashMap<>();

    private DiskStore(List<Disk> saved) {
        saved.forEach(disk -> disks.put(disk.id, disk.data));
    }

    public static DiskStore of(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public void put(UUID id, CompoundTag data) {
        disks.remove(id);
        disks.put(id, data);
        while (disks.size() > Limits.MAX_STORED_DISKS) {
            UUID oldest = disks.keySet().iterator().next();
            disks.remove(oldest);
            LOGGER.warn("More than {} stored disks: the oldest one, {}, is forgotten", Limits.MAX_STORED_DISKS, oldest);
        }
        setDirty();
    }

    /** @return the data, which is removed from the store, or null */
    public @Nullable CompoundTag take(UUID id) {
        CompoundTag data = disks.remove(id);
        if (data != null) {
            setDirty();
        }
        return data;
    }
}
