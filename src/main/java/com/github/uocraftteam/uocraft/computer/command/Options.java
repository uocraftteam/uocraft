package com.github.uocraftteam.uocraft.computer.command;

import com.github.uocraftteam.uocraft.computer.ShellError;

import java.util.ArrayList;
import java.util.List;

/** The leading {@code -x} flags of a command and what comes after them. */
record Options(String flags, List<String> operands) {
    static Options of(Context context, String allowed) {
        StringBuilder flags = new StringBuilder();
        List<String> arguments = context.arguments();
        int i = 0;
        for (; i < arguments.size(); i++) {
            String argument = arguments.get(i);
            if (argument.equals("--")) {
                i++;
                break;
            }
            if (argument.length() < 2 || argument.charAt(0) != '-') {
                break;
            }
            for (char flag : argument.substring(1).toCharArray()) {
                if (allowed.indexOf(flag) < 0) {
                    throw new ShellError(context.name() + ": invalid option -- '" + flag + "'");
                }
                flags.append(flag);
            }
        }
        return new Options(flags.toString(), new ArrayList<>(arguments.subList(i, arguments.size())));
    }

    boolean has(char flag) {
        return flags.indexOf(flag) >= 0;
    }
}
