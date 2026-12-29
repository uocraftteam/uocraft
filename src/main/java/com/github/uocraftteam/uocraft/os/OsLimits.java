package com.github.uocraftteam.uocraft.os;

/** Every limit of the simulated system, so that one server can never grow or work without bound. */
public final class OsLimits {
    /** Characters in one file, a mailbox included. */
    public static final int MAX_FILE_CHARS = 8192;
    /** Characters in all the files of a server together. */
    public static final int MAX_TOTAL_CHARS = 64 * 1024;
    /** Files and directories in a server. The home and mailbox of a new user are allowed past it. */
    public static final int MAX_NODES = 384;
    public static final int MAX_NAME = 32;
    public static final int MAX_DEPTH = 10;
    public static final int MAX_PATH = 256;
    public static final int MAX_USERS = 48;
    public static final int MAX_USERNAME = 16;

    public static final int MAX_COMMAND = 256;
    public static final int MAX_STAGES = 6;
    /** Characters that can flow through a pipe. */
    public static final int MAX_PIPE_CHARS = 32 * 1024;
    /** Lines and characters a command can print on the terminal. */
    public static final int MAX_OUTPUT_LINES = 200;
    public static final int MAX_OUTPUT_CHARS = 16 * 1024;
    /** Characters in a message sent with write, wall or mail from the windows. */
    public static final int MAX_MESSAGE = 200;

    /** Tables looked at on each side of a computer to find the server of its row. */
    public static final int MAX_ROW = 256;
    /** Server disks a world keeps. When full no new one is made; none is ever deleted. */
    public static final int MAX_DISKS = 256;

    public static final int MAX_TASKS = 20;
    public static final int MAX_TASK_TITLE = 40;
    public static final int MAX_STATEMENT = 1000;
    public static final int MAX_COMMENT = 200;
    /** Characters of all statements, submissions and grades of a server, apart from the files. */
    public static final int MAX_TASK_CHARS = 96 * 1024;

    /** Requests one player can send per second. */
    public static final int MAX_REQUESTS_PER_SECOND = 40;

    private OsLimits() {
    }
}
