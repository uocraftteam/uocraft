package com.github.uocraftteam.uocraft.os;

import com.github.uocraftteam.uocraft.Uocraft;
import com.mojang.serialization.Codec;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The disks of every server of a world. A server block and its item only carry the id of theirs, so breaking or
 * moving one loses nothing and clients never receive the files. Disks are never deleted: at
 * {@link OsLimits#MAX_DISKS} no new one is made, and a warning is logged.
 */
public final class DiskStore extends SavedData {
    private static final Codec<DiskStore> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, DiskData.CODEC)
            .xmap(DiskStore::new, DiskStore::save);

    private static final SavedDataType<DiskStore> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Uocraft.MODID, "server_disks"), DiskStore::new, CODEC);

    private final Map<UUID, ServerSystem> disks = new HashMap<>();

    public DiskStore() {
    }

    private DiskStore(Map<UUID, DiskData> saved) {
        saved.forEach((id, data) -> disks.put(id, ServerSystem.load(data)));
    }

    public static DiskStore of(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public @Nullable ServerSystem get(UUID id) {
        return disks.get(id);
    }

    /** The id the system is now saved under, or null if there is no room for more disks. */
    public @Nullable UUID add(ServerSystem system) {
        if (disks.size() >= OsLimits.MAX_DISKS) {
            Uocraft.LOGGER.warn("The world already has {} server disks: a new server cannot save anything", disks.size());
            return null;
        }
        UUID id = UUID.randomUUID();
        put(id, system);
        return id;
    }

    public void put(UUID id, ServerSystem system) {
        disks.put(id, system);
        setDirty();
    }

    private Map<UUID, DiskData> save() {
        Map<UUID, DiskData> saved = new LinkedHashMap<>();
        disks.forEach((id, system) -> saved.put(id, system.save()));
        return saved;
    }
}
