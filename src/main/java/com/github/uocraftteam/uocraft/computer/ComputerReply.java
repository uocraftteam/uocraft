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
        /** Opens the screen. */
        OPEN,
        /** The title is a directory; each line is "d", "name" or "f", "name", "size", separated by tabs. */
        LISTING,
        /** The title is a path and the lines its content. */
        FILE,
        SAVED,
        PAGE,
        /** Each line is "address", "name", "server or computer", "up or down" and flags, separated by tabs. */
        NETWORK,
        /** Each line is the sender, the date and the text of a mail, separated by tabs. */
        MAILBOX,
        /** Whether a message could be sent. The title is who it was for. */
        SENT,
        /** A message arrived. The title is "chat", "wall" or "mail", and the lines the sender and the text. */
        NOTICE,
        /**
         * Each line is a key and its values, separated by tabs: "server" and its address, "blocks", "computers" or "mail"
         * with how many there are and the most there can be, and "user" with a name and the computer they are using.
         */
        SERVER,
        /** Something could not be done. The error is the Unix message. */
        FAILED
    }

    public static final Type<ComputerReply> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Uocraft.MODID, "computer_reply"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ComputerReply> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ComputerReply::pos,
            ByteBufCodecs.VAR_INT.map(ordinal -> Kind.values()[ordinal], Kind::ordinal), ComputerReply::kind,
            ByteBufCodecs.stringUtf8(512), ComputerReply::title,
            ByteBufCodecs.stringUtf8(VirtualFileSystem.MAX_FILE_CHARS).apply(ByteBufCodecs.list(MAX_LINES)), ComputerReply::lines,
            ByteBufCodecs.stringUtf8(512), ComputerReply::error,
            ByteBufCodecs.stringUtf8(64), ComputerReply::host,
            ByteBufCodecs.stringUtf8(64), ComputerReply::ip,
            ComputerReply::new);

    @Override
    public Type<ComputerReply> type() {
        return TYPE;
    }
}
