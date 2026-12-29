package com.github.uocraftteam.uocraft.network;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.os.Limits;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Everything the screen of a computer shows, from the server to a player using it. */
public record ComputerStatePayload(BlockPos pos, boolean open, String hostname, boolean online, List<String> peers,
                                   List<Term> terminals, List<Process> processes, List<String> history)
        implements CustomPacketPayload {
    /**
     * A terminal. {@code screen} is the text that ends at position {@code written}, counted since the screen was
     * cleared for the {@code generation}th time; {@code length} is how long the whole screen is. When less than that
     * is sent, the rest is what the receiver already had, see {@link #merge}.
     */
    public record Term(int id, int generation, long written, int length, String screen, boolean busy) {
        public Term(int id, int generation, long written, String screen, boolean busy) {
            this(id, generation, written, screen.length(), screen, busy);
        }

        private static final StreamCodec<ByteBuf, Term> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Term::id,
                ByteBufCodecs.VAR_INT, Term::generation,
                ByteBufCodecs.VAR_LONG, Term::written,
                ByteBufCodecs.VAR_INT, Term::length,
                ByteBufCodecs.stringUtf8(Limits.SCROLLBACK), Term::screen,
                ByteBufCodecs.BOOL, Term::busy,
                Term::new);

        /** Only what was written after that position. */
        public Term since(long position) {
            int fresh = (int) Math.clamp(written - position, 0, screen.length());
            return new Term(id, generation, written, length, screen.substring(screen.length() - fresh), busy);
        }

        /** The whole screen, given what was there before. */
        public Term merge(@Nullable Term old) {
            if (screen.length() >= length) {
                return this;
            }
            String text = screen;
            if (old != null && old.generation == generation) {
                long start = written - screen.length();
                int kept = (int) Math.clamp(old.screen.length() - (old.written - start), 0, old.screen.length());
                text = old.screen.substring(0, kept) + screen;
                text = text.substring(Math.max(0, text.length() - length));
            }
            return new Term(id, generation, written, text, busy);
        }
    }

    /** This state with whole screens, given the previous one. */
    public ComputerStatePayload merge(@Nullable ComputerStatePayload old) {
        List<Term> merged = terminals.stream()
                .map(term -> term.merge(old == null ? null : old.terminals.stream()
                        .filter(before -> before.id == term.id)
                        .findFirst().orElse(null)))
                .toList();
        return new ComputerStatePayload(pos, open, hostname, online, peers, merged, processes, history);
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
