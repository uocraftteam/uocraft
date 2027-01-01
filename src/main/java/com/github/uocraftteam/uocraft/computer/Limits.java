package com.github.uocraftteam.uocraft.computer;

/** Every bound of the simulated computer. A player's script can never exceed them. */
public final class Limits {
    /** Work units all computers together may use in one server tick. */
    public static final int GLOBAL_BUDGET = 6000;
    /** Work units one computer may use in one server tick. */
    public static final int COMPUTER_BUDGET = 600;
    /** Work units a task runs before the next one gets its turn. */
    public static final int TASK_SLICE = 20;

    public static final int MAX_PROCESSES = 16;
    public static final int MAX_PIPELINE = 8;
    /** Terminals one player may have in the same computer. */
    public static final int MAX_TERMINALS = 4;
    /** Computers reached one from another with ssh. */
    public static final int MAX_HOPS = 4;
    public static final int MAX_STACK = 200;

    public static final int MAX_FILE_SIZE = VirtualFileSystem.MAX_FILE_CHARS;

    public static final int MAX_LINE = 1024;
    public static final int MAX_SOURCE = MAX_FILE_SIZE;
    public static final int MAX_NESTING = 24;
    public static final int MAX_WORD = 4096;
    public static final int MAX_ARGS = 256;
    public static final int MAX_EXPANSION = 8192;
    public static final int MAX_VARIABLES = 128;
    public static final int MAX_VARIABLE_BYTES = 16384;

    public static final int PIPE_BUFFER = 4096;
    /** Characters a terminal keeps on screen. */
    public static final int SCROLLBACK = 8000;
    public static final int MAX_PENDING_INPUT = 16;
    public static final int MAX_HISTORY = 50;

    public static final int MAX_MESSAGE = 256;
    public static final int MAX_QUEUE = 16;
    public static final int MAX_PORTS = 8;

    private Limits() {
    }
}
