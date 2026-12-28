package com.github.uocraftteam.uocraft.network;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.os.Limits;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Everything the screen of a computer shows, from the server to a player using it. */
public record ComputerStatePayload(BlockPos pos, boolean open, String hostname, boolean online, List<String> peers,
                                   List<Term> terminals, List<Process> processes, List<String> history)
        implements CustomPacketPayload {
    public record Term(int id, String screen, boolean busy) {
        private static final StreamCodec<ByteBuf, Term> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Term::id,
                ByteBufCodecs.stringUtf8(Limits.SCROLLBACK), Term::screen,
                ByteBufCodecs.BOOL, Term::busy,
                Term::new);
    }

    public record Process(int pid, int tty, String command) {
        private static final StreamCodec<ByteBuf, Process> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Process::pid,
                ByteBufCodecs.VAR_INT, Process::tty,
                ByteBufCodecs.STRING_UTF8, Process::command,
                Process::new);
    }

    public static final Type<ComputerStatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Uocraft.MODID, "computer_state"));

    private static final StreamCodec<ByteBuf, List<String>> STRINGS =
            ByteBufCodecs.<ByteBuf, String>list().apply(ByteBufCodecs.STRING_UTF8);

    public static final StreamCodec<ByteBuf, ComputerStatePayload> CODEC = StreamCodec.of(
            (buffer, state) -> {
                BlockPos.STREAM_CODEC.encode(buffer, state.pos);
                buffer.writeBoolean(state.open);
                ByteBufCodecs.STRING_UTF8.encode(buffer, state.hostname);
                buffer.writeBoolean(state.online);
                STRINGS.encode(buffer, state.peers);
                Term.CODEC.apply(ByteBufCodecs.list()).encode(buffer, state.terminals);
                Process.CODEC.apply(ByteBufCodecs.list()).encode(buffer, state.processes);
                STRINGS.encode(buffer, state.history);
            },
            buffer -> new ComputerStatePayload(
                    BlockPos.STREAM_CODEC.decode(buffer),
                    buffer.readBoolean(),
                    ByteBufCodecs.STRING_UTF8.decode(buffer),
                    buffer.readBoolean(),
                    STRINGS.decode(buffer),
                    Term.CODEC.apply(ByteBufCodecs.list()).decode(buffer),
                    Process.CODEC.apply(ByteBufCodecs.list()).decode(buffer),
                    STRINGS.decode(buffer)));

    @Override
    public Type<ComputerStatePayload> type() {
        return TYPE;
    }
}
