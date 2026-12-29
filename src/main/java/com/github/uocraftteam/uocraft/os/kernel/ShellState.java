package com.github.uocraftteam.uocraft.os.kernel;

import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.ShellError;
import com.github.uocraftteam.uocraft.os.fs.FileSystem;
import com.github.uocraftteam.uocraft.os.shell.Node;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Variables, parameters and working directory of a shell. Subshells get a copy. */
public final class ShellState {
    private final Map<String, String> variables = new LinkedHashMap<>();
    private final Set<String> exported = new LinkedHashSet<>();
    private final Map<String, Node> functions = new LinkedHashMap<>();
    private int size;
    public String cwd = FileSystem.HOME;
    /** The result of the last command, {@code $?}. */
    public int status;
    public String scriptName = "sh";
    public List<String> parameters = List.of();
    /** Process id of the last background command, {@code $!}. */
    public int lastBackground;

    public ShellState() {
        set("PATH", FileSystem.HOME + "/bin");
    }

    public @Nullable Node function(String name) {
        return functions.get(name);
    }

    public Set<String> functionNames() {
        return functions.keySet();
    }

    void define(String name, Node body) {
        if (functions.size() >= Limits.MAX_FUNCTIONS && !functions.containsKey(name)) {
            throw new ShellError("sh: " + name + ": too many functions");
        }
        functions.put(name, body);
    }

    public ShellState copy() {
        ShellState copy = new ShellState();
        copy.variables.clear();
        copy.functions.putAll(functions);
        copy.variables.putAll(variables);
        copy.exported.addAll(exported);
        copy.size = size;
        copy.cwd = cwd;
        copy.status = status;
        copy.scriptName = scriptName;
        copy.parameters = parameters;
        copy.lastBackground = lastBackground;
        return copy;
    }

    /** The state a script starts with: only what was exported comes along. */
    public ShellState forScript(String name, List<String> arguments) {
        ShellState script = new ShellState();
        for (String variable : exported) {
            String value = variables.get(variable);
            if (value != null) {
                script.set(variable, value);
                script.exported.add(variable);
            }
        }
        script.cwd = cwd;
        script.scriptName = name;
        script.parameters = List.copyOf(arguments);
        return script;
    }

    public @Nullable String variable(String name) {
        return variables.get(name);
    }

    public void set(String name, String value) {
        String old = variables.get(name);
        int newSize = size + value.length() - (old == null ? -name.length() : old.length());
        if (value.length() > Limits.MAX_WORD || newSize > Limits.MAX_VARIABLE_BYTES
                || old == null && variables.size() >= Limits.MAX_VARIABLES) {
            throw new ShellError("sh: " + name + ": out of memory");
        }
        size = newSize;
        variables.put(name, value);
    }

    public void unset(String name) {
        String old = variables.remove(name);
        if (old != null) {
            size -= name.length() + old.length();
        }
        exported.remove(name);
    }

    public void export(String name) {
        exported.add(name);
    }
}
