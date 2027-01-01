package com.github.uocraftteam.uocraft.computer.kernel;

import com.github.uocraftteam.uocraft.computer.ShellError;
import com.github.uocraftteam.uocraft.computer.UserFiles;
import com.github.uocraftteam.uocraft.computer.shell.Node;
import org.jspecify.annotations.Nullable;

import java.util.List;

final class Redirects {
    private Redirects() {
    }

    /** The words of the redirections that have a target, to be expanded first. */
    static List<Expander.Item> words(List<Node.Redirect> redirects) {
        return redirects.stream()
                .filter(redirect -> redirect.target() != null)
                .map(redirect -> new Expander.Item(redirect.target(), false))
                .toList();
    }

    /** @return the new streams, or null if a file could not be opened, which is already reported */
    static @Nullable Io apply(Kernel kernel, ShellState state, Io io, List<Node.Redirect> redirects, List<List<String>> targets) {
        Io result = io;
        int target = 0;
        for (Node.Redirect redirect : redirects) {
            String name = redirect.target() == null ? "" : targets.get(target++).getFirst();
            try {
                result = switch (redirect.operator()) {
                    case "2>&1" -> result.withErr(result.out());
                    case ">&2" -> result.withOut(result.err());
                    case "<" -> result.withIn(Input.of(kernel.files(state.user).read(UserFiles.resolve(state.cwd, name))));
                    case ">" -> result.withOut(file(kernel, state, name, false));
                    case ">>" -> result.withOut(file(kernel, state, name, true));
                    case "2>" -> result.withErr(file(kernel, state, name, false));
                    default -> result.withErr(file(kernel, state, name, true));
                };
            } catch (ShellError e) {
                io.err().write("sh: " + name + ": " + e.getMessage() + "\n");
                return null;
            }
        }
        return result;
    }

    private static Output file(Kernel kernel, ShellState state, String name, boolean append) {
        if (name.equals(UserFiles.NULL_DEVICE)) {
            return Output.NULL;
        }
        UserFiles files = kernel.files(state.user);
        String path = UserFiles.resolve(state.cwd, name);
        if (append) {
            files.append(path, "");
        } else {
            files.write(path, "");
        }
        return text -> {
            try {
                files.append(path, text);
            } catch (ShellError e) {
                throw new ShellError("sh: " + name + ": " + e.getMessage());
            }
        };
    }
}
