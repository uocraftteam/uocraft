package com.github.uocraftteam.uocraft.os;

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
    public static final int MAX_TERMINALS = 4;
    public static final int MAX_STACK = 256;
    public static final int MAX_FUNCTIONS = 32;

    /** Disks of broken computers and servers the world remembers until they are placed again. */
    public static final int MAX_STORED_DISKS = 256;
    public static final int MAX_PACKAGES = 32;
    public static final int MAX_PACKAGES_PER_AUTHOR = 8;
    public static final int MAX_PACKAGE_SIZE = 4096;
    public static final int MAX_DESCRIPTION = 64;
    public static final int MAX_CRON_JOBS = 8;
    /** Ticks between two beeps of a computer. */
    public static final int BEEP_INTERVAL = 10;
    public static final int MAX_COMPLETIONS = 64;
    /** Longest line that Tab completes. */
    public static final int MAX_COMPLETED_LINE = 256;

    public static final int MAX_FILE_SIZE = 8192;
    public static final int MAX_FILES = 128;
    public static final int MAX_DISK_SIZE = 65536;
    public static final int MAX_NAME = 32;
    public static final int MAX_PATH_DEPTH = 8;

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
    public static final int MAX_COMPUTERS_PER_SERVER = 64;
    /** Blocks a network card can reach. */
    public static final int CARD_RANGE = 64;

    private Limits() {
    }
}
