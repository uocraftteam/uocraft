package com.github.uocraftteam.uocraft.network;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.os.Limits;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Something a player asks a computer to do. {@code number} is a terminal or a process, {@code text} a typed line
 * or a path, and {@code content} what to write in a file. The codec rejects longer strings.
 */
public record ComputerActionPayload(BlockPos pos, Action action, int number, String text, String content)
        implements CustomPacketPayload {
    public enum Action {
        NEW_TERMINAL,
        CLOSE_TERMINAL,
        INPUT,
        INTERRUPT,
        END_INPUT,
        LIST,
        READ,
        WRITE,
        CREATE_FILE,
        MAKE_DIRECTORY,
        DELETE,
        RUN,
        KILL,
        /** Tab in the terminal {@code number}: {@code text} is the line. */
        COMPLETE,
        /** {@code text} is the path, {@code content} the new one. */
        MOVE,
        COPY,
        PACKAGES,
        /** {@code text} is the script, {@code content} the description. */
        PUBLISH,
        INSTALL,
        UNPUBLISH,
        /** Clears the screen of the terminal {@code number}. */
        CLEAR,
        /** The player closed the screen. */
        CLOSE
    }

    public static final Type<ComputerActionPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Uocraft.MODID, "computer_action"));

    public static final StreamCodec<ByteBuf, ComputerActionPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ComputerActionPayload::pos,
            ByteBufCodecs.idMapper(index -> Action.values()[Math.floorMod(index, Action.values().length)], Action::ordinal),
            ComputerActionPayload::action,
            ByteBufCodecs.VAR_INT, ComputerActionPayload::number,
            ByteBufCodecs.stringUtf8(Limits.MAX_LINE), ComputerActionPayload::text,
            ByteBufCodecs.stringUtf8(Limits.MAX_FILE_SIZE), ComputerActionPayload::content,
            ComputerActionPayload::new);

    @Override
    public Type<ComputerActionPayload> type() {
        return TYPE;
    }
}
