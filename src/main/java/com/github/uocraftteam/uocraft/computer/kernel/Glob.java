package com.github.uocraftteam.uocraft.computer.kernel;

import com.github.uocraftteam.uocraft.computer.ShellError;
import com.github.uocraftteam.uocraft.computer.UserFiles;

import java.util.ArrayList;
import java.util.List;

/** {@code *} and {@code ?} in the last part of a path. */
final class Glob {
    private Glob() {
    }

    static List<String> expand(UserFiles files, String cwd, String pattern) {
        int slash = pattern.lastIndexOf('/');
        String prefix = pattern.substring(0, slash + 1).replace("\\", "");
        String name = pattern.substring(slash + 1);
        List<String> matches = new ArrayList<>();
        try {
            String directory = prefix.isEmpty() ? cwd : UserFiles.resolve(cwd, prefix);
            for (String entry : files.list(directory)) {
                if ((!entry.startsWith(".") || name.startsWith(".")) && matches(name, entry)) {
                    matches.add(prefix + entry);
                }
            }
        } catch (ShellError e) {
            return List.of();
        }
        return matches;
    }

    /** Backtracks only to the last star, so the time is bounded by the product of both lengths. */
    private static boolean matches(String pattern, String text) {
        int p = 0;
        int t = 0;
        int star = -1;
        int resume = 0;
        while (t < text.length()) {
            if (p < pattern.length() && pattern.charAt(p) == '*') {
                star = p++;
                resume = t;
            } else if (p < pattern.length() && pattern.charAt(p) == '?') {
                p++;
                t++;
            } else if (p < pattern.length() && pattern.charAt(p) == '\\' && p + 1 < pattern.length()
                    && pattern.charAt(p + 1) == text.charAt(t)) {
                p += 2;
                t++;
            } else if (p < pattern.length() && pattern.charAt(p) == text.charAt(t)) {
                p++;
                t++;
            } else if (star >= 0) {
                p = star + 1;
                t = ++resume;
            } else {
                return false;
            }
        }
        while (p < pattern.length() && pattern.charAt(p) == '*') {
            p++;
        }
        return p == pattern.length();
    }
}
