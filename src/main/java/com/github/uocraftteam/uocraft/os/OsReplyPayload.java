package com.github.uocraftteam.uocraft.os;

import com.github.uocraftteam.uocraft.Uocraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the server tells the client about the computer at {@code computer}. */
public record OsReplyPayload(BlockPos computer, int kind, String target, String data, long number)
        implements CustomPacketPayload {
    /** Open the screen. */
    public static final int OPEN = 0;
    /** target: user, host, home and working directory, one per line; data: motd; number: 1 for the admin. */
    public static final int HELLO = 1;
    public static final int OFFLINE = 2;
    /** target: working directory; data: output; number: 1 to clear the terminal first. */
    public static final int TERM = 3;
    /** target: directory; data: one "d|f, permissions, owner, size, name" line per entry, tab separated. */
    public static final int LIST = 4;
    /** target: directory; data: why it could not be listed. */
    public static final int LIST_ERROR = 5;
    /** target: path; data: content; number: revision * 2, plus 1 if writable. */
    public static final int FILE = 6;
    /** target: path; data: why the file could not be read or saved. */
    public static final int FILE_ERROR = 7;
    /** target: path; number: its revision, or 0 if it is gone. */
    public static final int STAT = 8;
    public static final int SAVED = 9;
    public static final int CONFLICT = 10;
    /** data: the mailbox. */
    public static final int MAIL = 11;
    /** target: sender; data: message; number: {@link #FROM_WRITE}, {@link #FROM_WALL} or {@link #NEW_MAIL}. */
    public static final int NOTICE = 12;
    /** data: see the server window. */
    public static final int STATUS = 13;
    /** data: the outcome of an action of a window; number: 1 if it failed. */
    public static final int RESULT = 14;
    /** Files changed: ask again for what is on screen. */
    public static final int CHANGED = 15;
    /** target: the line it was asked for; data: what to add to it, then the choices, one per line. */
    public static final int COMPLETE = 16;
    /** data: see {@code OsSessions.sendTasks}. */
    public static final int TASKS = 17;
    /** number: task; data: see {@code OsSessions.sendTask}. */
    public static final int TASK = 18;

    public static final int FROM_WRITE = 0;
    public static final int FROM_WALL = 1;
    public static final int NEW_MAIL = 2;

    public static final Type<OsReplyPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Uocraft.MODID, "os_reply"));

    public static final StreamCodec<ByteBuf, OsReplyPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, OsReplyPayload::computer,
            ByteBufCodecs.VAR_INT, OsReplyPayload::kind,
            ByteBufCodecs.stringUtf8(1024), OsReplyPayload::target,
            ByteBufCodecs.stringUtf8(64 * 1024), OsReplyPayload::data,
            ByteBufCodecs.VAR_LONG, OsReplyPayload::number,
            OsReplyPayload::new);

    @Override
    public Type<OsReplyPayload> type() {
        return TYPE;
    }
}
