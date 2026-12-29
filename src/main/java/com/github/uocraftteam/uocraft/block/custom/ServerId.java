package com.github.uocraftteam.uocraft.block.custom;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.Optional;
import java.util.UUID;

/** All the item of a server carries: which disk is its own and who administers it while it has none. */
public record ServerId(Optional<UUID> disk, Optional<UUID> admin) {
    public static final Codec<ServerId> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.STRING_CODEC.optionalFieldOf("disk").forGetter(ServerId::disk),
            UUIDUtil.STRING_CODEC.optionalFieldOf("admin").forGetter(ServerId::admin)
    ).apply(i, ServerId::new));
}
