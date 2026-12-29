package com.github.uocraftteam.uocraft.os;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.Optional;

/** Everything a server saves, both with the world and inside its item. */
public record DiskData(String admin, long revision, List<User> users, List<Entry> entries,
                       Optional<List<Member>> groups) {
    public record Member(String user, String group) {
        static final Codec<Member> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("user").forGetter(Member::user),
                Codec.STRING.fieldOf("group").forGetter(Member::group)
        ).apply(i, Member::new));
    }

    public record User(String uuid, String name) {
        static final Codec<User> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("uuid").forGetter(User::uuid),
                Codec.STRING.fieldOf("name").forGetter(User::name)
        ).apply(i, User::new));
    }

    public record Entry(String path, boolean directory, String owner, int mode, long time, long revision, String content,
                        String group) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("path").forGetter(Entry::path),
                Codec.BOOL.fieldOf("dir").forGetter(Entry::directory),
                Codec.STRING.fieldOf("owner").forGetter(Entry::owner),
                Codec.INT.fieldOf("mode").forGetter(Entry::mode),
                Codec.LONG.fieldOf("time").forGetter(Entry::time),
                Codec.LONG.fieldOf("rev").forGetter(Entry::revision),
                Codec.STRING.optionalFieldOf("content", "").forGetter(Entry::content),
                // Missing in disks saved before there were groups: the file belongs to the group of its owner
                Codec.STRING.optionalFieldOf("group", "").forGetter(Entry::group)
        ).apply(i, Entry::new));
    }

    public static final Codec<DiskData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("admin", "").forGetter(DiskData::admin),
            Codec.LONG.fieldOf("revision").forGetter(DiskData::revision),
            User.CODEC.listOf().fieldOf("users").forGetter(DiskData::users),
            Entry.CODEC.listOf().fieldOf("entries").forGetter(DiskData::entries),
            Member.CODEC.listOf().optionalFieldOf("groups").forGetter(DiskData::groups)
    ).apply(i, DiskData::new));
}
