package com.github.uocraftteam.uocraft.computer.kernel;

/** The three standard streams of a command. */
public record Io(Input in, Output out, Output err) {
    public Io withIn(Input input) {
        return new Io(input, out, err);
    }

    public Io withOut(Output output) {
        return new Io(in, output, err);
    }

    public Io withErr(Output error) {
        return new Io(in, out, error);
    }
}
