package com.github.uocraftteam.uocraft.network;

import com.github.uocraftteam.uocraft.Uocraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The answer to one request of the files window or the editor. */
public record ComputerReplyPayload(BlockPos pos, Kind kind, String path, String content) implements CustomPacketPayload {
    public enum Kind {
        /** The content of a file. */
        FILE,
        /** A directory: one entry per line, {@code d} or {@code f}, a space and the name. */
        LISTING,
        SAVED,
        /** A script was started in the terminal whose number is the content. */
        STARTED,
        ERROR
    }

    public static final Type<ComputerReplyPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Uocraft.MODID, "computer_reply"));

    public static final StreamCodec<ByteBuf, ComputerReplyPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ComputerReplyPayload::pos,
            ByteBufCodecs.idMapper(index -> Kind.values()[Math.floorMod(index, Kind.values().length)], Kind::ordinal),
            ComputerReplyPayload::kind,
            ByteBufCodecs.STRING_UTF8, ComputerReplyPayload::path,
            ByteBufCodecs.STRING_UTF8, ComputerReplyPayload::content,
            ComputerReplyPayload::new);

    @Override
    public Type<ComputerReplyPayload> type() {
        return TYPE;
    }
}
