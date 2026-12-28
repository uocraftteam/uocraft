package com.github.uocraftteam.uocraft.os;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/** Everything a server saves, both with the world and inside its item. */
public record DiskData(String admin, long revision, List<User> users, List<Entry> entries) {
    public record User(String uuid, String name) {
        static final Codec<User> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("uuid").forGetter(User::uuid),
                Codec.STRING.fieldOf("name").forGetter(User::name)
        ).apply(i, User::new));
    }

    public record Entry(String path, boolean directory, String owner, int mode, long time, long revision, String content) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("path").forGetter(Entry::path),
                Codec.BOOL.fieldOf("dir").forGetter(Entry::directory),
                Codec.STRING.fieldOf("owner").forGetter(Entry::owner),
                Codec.INT.fieldOf("mode").forGetter(Entry::mode),
                Codec.LONG.fieldOf("time").forGetter(Entry::time),
                Codec.LONG.fieldOf("rev").forGetter(Entry::revision),
                Codec.STRING.optionalFieldOf("content", "").forGetter(Entry::content)
        ).apply(i, Entry::new));
    }

    public static final Codec<DiskData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("admin", "").forGetter(DiskData::admin),
            Codec.LONG.fieldOf("revision").forGetter(DiskData::revision),
            User.CODEC.listOf().fieldOf("users").forGetter(DiskData::users),
            Entry.CODEC.listOf().fieldOf("entries").forGetter(DiskData::entries)
    ).apply(i, DiskData::new));
}
