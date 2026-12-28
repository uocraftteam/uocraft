package com.github.uocraftteam.uocraft.os;

import com.github.uocraftteam.uocraft.Uocraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Something the client asks of the server it is logged into through the computer at {@code computer}. */
public record OsRequestPayload(BlockPos computer, int op, String target, String data, long number)
        implements CustomPacketPayload {
    public static final int HELLO = 0;
    public static final int CLOSE = 1;
    /** data: command line. */
    public static final int EXEC = 2;
    /** target: directory. */
    public static final int LIST = 3;
    public static final int READ = 4;
    public static final int STAT = 5;
    /** number: revision the text was read at, or -1 to overwrite anyway. */
    public static final int SAVE = 6;
    public static final int MKDIR = 7;
    public static final int TOUCH = 8;
    public static final int DELETE = 9;
    public static final int MAIL_READ = 10;
    /** target: user. */
    public static final int MAIL_SEND = 11;
    public static final int MAIL_CLEAR = 12;
    /** target: user, or empty for everyone. */
    public static final int SAY = 13;
    public static final int STATUS = 14;

    public static final Type<OsRequestPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Uocraft.MODID, "os_request"));

    public static final StreamCodec<ByteBuf, OsRequestPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, OsRequestPayload::computer,
            ByteBufCodecs.VAR_INT, OsRequestPayload::op,
            ByteBufCodecs.stringUtf8(OsLimits.MAX_PATH), OsRequestPayload::target,
            ByteBufCodecs.stringUtf8(OsLimits.MAX_FILE_CHARS), OsRequestPayload::data,
            ByteBufCodecs.VAR_LONG, OsRequestPayload::number,
            OsRequestPayload::new);

    @Override
    public Type<OsRequestPayload> type() {
        return TYPE;
    }
}
