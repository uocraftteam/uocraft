package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.Uocraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client asks of the computer it has open. The server decides what to do with it. */
public record ComputerRequest(BlockPos pos, Op op, String argument, String data) implements CustomPacketPayload {
    public static final int MAX_ARGUMENT = 256;

    public enum Op {
        COMMAND, LIST, READ, WRITE, MAKE_DIRECTORY, CREATE_FILE, DELETE, PAGE, NETWORK,
        /** The argument is what there is before the cursor of the terminal. */
        COMPLETE,
        /** The argument is the source and the data the destination. */
        MOVE, COPY,
        BOOKMARKS,
        /** Adds the address to the bookmarks, or takes it out. */
        BOOKMARK,
        CHAT_OPEN,
        /** The argument is the computer, or "all", and the data the text. */
        CHAT_SEND,
        /** The argument is "y" or "n". */
        MESG
    }

    public static final Type<ComputerRequest> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Uocraft.MODID, "computer_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ComputerRequest> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ComputerRequest::pos,
            ByteBufCodecs.VAR_INT.map(ordinal -> Op.values()[ordinal], Op::ordinal), ComputerRequest::op,
            ByteBufCodecs.stringUtf8(MAX_ARGUMENT), ComputerRequest::argument,
            ByteBufCodecs.stringUtf8(VirtualFileSystem.MAX_FILE_CHARS), ComputerRequest::data,
            ComputerRequest::new);

    @Override
    public Type<ComputerRequest> type() {
        return TYPE;
    }
}
