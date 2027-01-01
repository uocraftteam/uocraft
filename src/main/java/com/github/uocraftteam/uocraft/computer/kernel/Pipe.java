package com.github.uocraftteam.uocraft.computer.kernel;

import com.github.uocraftteam.uocraft.computer.Limits;

/** A bounded buffer between two stages of a pipeline. */
final class Pipe implements Input, Output {
    private final StringBuilder buffer = new StringBuilder();
    boolean writerClosed;
    boolean readerClosed;

    @Override
    public void write(String text) {
        // A writer waits once the buffer is full, but several writes can happen in one step
        if (!readerClosed && buffer.length() < Limits.PIPE_BUFFER * 4) {
            buffer.append(text);
        }
    }

    @Override
    public boolean full() {
        return buffer.length() >= Limits.PIPE_BUFFER;
    }

    @Override
    public boolean broken() {
        return readerClosed;
    }

    @Override
    public String readLine() {
        int end = buffer.indexOf("\n");
        // A line longer than the pipe is handed over in pieces, or nobody could move on
        if (end >= 0) {
            String line = buffer.substring(0, end);
            buffer.delete(0, end + 1);
            return line;
        }
        if (buffer.isEmpty()) {
            return writerClosed ? END : WAIT;
        }
        if (!writerClosed && !full()) {
            return WAIT;
        }
        String rest = buffer.toString();
        buffer.setLength(0);
        return rest;
    }
}
