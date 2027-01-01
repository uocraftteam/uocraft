package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * What a player sees of a running computer, sent whenever it changes: their terminals, all the processes and the
 * commands they typed. {@code ip} is empty without network.
 */
public record ComputerState(BlockPos pos, String host, String ip, List<Term> terminals, List<Process> processes,
                            List<String> history) implements CustomPacketPayload {
    public record Term(int id, String screen) {
        private static final StreamCodec<ByteBuf, Term> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Term::id,
                ByteBufCodecs.stringUtf8(Limits.SCROLLBACK), Term::screen,
                Term::new);
    }

    /** {@code killable} tells whether this player may end it. */
    public record Process(int pid, int tty, String user, String command, boolean killable) {
        private static final StreamCodec<ByteBuf, Process> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Process::pid,
                ByteBufCodecs.VAR_INT, Process::tty,
                ByteBufCodecs.STRING_UTF8, Process::user,
                ByteBufCodecs.STRING_UTF8, Process::command,
                ByteBufCodecs.BOOL, Process::killable,
                Process::new);
    }

    public static final Type<ComputerState> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Uocraft.MODID, "computer_state"));

    public static final StreamCodec<ByteBuf, ComputerState> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ComputerState::pos,
            ByteBufCodecs.STRING_UTF8, ComputerState::host,
            ByteBufCodecs.STRING_UTF8, ComputerState::ip,
            Term.CODEC.apply(ByteBufCodecs.list(Limits.MAX_TERMINALS)), ComputerState::terminals,
            Process.CODEC.apply(ByteBufCodecs.list(Limits.MAX_PROCESSES)), ComputerState::processes,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(Limits.MAX_HISTORY)), ComputerState::history,
            ComputerState::new);

    public static ComputerState of(ComputerBlockEntity computer, Lan lan, User user) {
        Lan.Host self = lan.hostOf(computer);
        var kernel = computer.kernel();
        return new ComputerState(computer.getBlockPos(), computer.hostname(), self == null ? "" : self.ip(),
                kernel.terminals(user).stream().map(terminal -> new Term(terminal.id(), terminal.screen())).toList(),
                kernel.processes().stream().map(process -> new Process(process.pid, process.tty, process.user.name(),
                        process.command, kernel.mayKill(user, process))).toList(),
                kernel.history(user));
    }

    @Override
    public Type<ComputerState> type() {
        return TYPE;
    }
}
