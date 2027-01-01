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
        LIST, READ, WRITE, MAKE_DIRECTORY, CREATE_FILE, DELETE, PAGE, NETWORK,
        /** Opens a terminal and types the data in it, if there is any. */
        TERMINAL,
        /** For these ones the argument is the number of the terminal. INPUT types the data. */
        INPUT, END_INPUT, INTERRUPT, CLOSE_TERMINAL,
        /** The argument is the number of a process. */
        KILL,
        /** Sends the data to the player in the argument: a live message (to everybody if there is no name) or mail. */
        SAY, MAIL,
        READ_MAIL, CLEAR_MAIL,
        /** About the server in charge of the network. */
        SERVER,
        /** The player closed the screen. */
        CLOSE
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
