package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.Uocraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * What the server shows of a computer. Every reply also carries its name and address, empty if it has no network.
 * {@code error} is empty when all went well.
 */
public record ComputerReply(BlockPos pos, Kind kind, String title, List<String> lines, String error,
                            String host, String ip) implements CustomPacketPayload {
    private static final int MAX_LINES = VirtualFileSystem.MAX_FILE_CHARS + 1;

    public enum Kind {
        /** Opens the screen. The title is the prompt and the only line the number of unread messages. */
        OPEN,
        /** Output of a command. The title is the new prompt. */
        OUTPUT,
        CLEAR,
        /** The title is a directory; each line is "d", "name" or "f", "name", "size", separated by tabs. */
        LISTING,
        /** The title is a path and the lines its content. */
        FILE,
        SAVED,
        PAGE,
        /** Each line is "address", "name", "server or computer", "up or down" and flags, separated by tabs. */
        NETWORK,
        /** The title is the completed text; the first line is what was asked and the rest the choices. */
        COMPLETION,
        BOOKMARKS,
        /** The title says whether messages are accepted ("y" or "n") and the lines are the history. */
        CHAT,
        /** A message has arrived: the title is who sends it and the line its text. */
        NOTIFY
    }

    public static final Type<ComputerReply> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Uocraft.MODID, "computer_reply"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ComputerReply> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ComputerReply::pos,
            ByteBufCodecs.VAR_INT.map(ordinal -> Kind.values()[ordinal], Kind::ordinal), ComputerReply::kind,
            ByteBufCodecs.stringUtf8(512), ComputerReply::title,
            ByteBufCodecs.stringUtf8(Shell.MAX_PIPE_CHARS).apply(ByteBufCodecs.list(MAX_LINES)), ComputerReply::lines,
            ByteBufCodecs.stringUtf8(512), ComputerReply::error,
            ByteBufCodecs.stringUtf8(64), ComputerReply::host,
            ByteBufCodecs.stringUtf8(64), ComputerReply::ip,
            ComputerReply::new);

    @Override
    public Type<ComputerReply> type() {
        return TYPE;
    }
}
