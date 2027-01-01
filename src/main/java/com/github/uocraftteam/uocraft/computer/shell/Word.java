package com.github.uocraftteam.uocraft.computer.shell;

import org.jspecify.annotations.Nullable;

import java.util.List;

/** A word of the shell before expansion. */
public record Word(List<Part> parts) {
    public sealed interface Part {
    }

    public record Text(String text, boolean quoted) implements Part {
    }

    /** {@code $name}, {@code ${name}} or {@code ${name:-fallback}}. */
    public record Variable(String name, boolean quoted, @Nullable Word fallback) implements Part {
    }

    /** {@code $(script)}. */
    public record Substitution(Node script, boolean quoted) implements Part {
    }

    /** {@code $((expression))}. */
    public record Arithmetic(Word expression, boolean quoted) implements Part {
    }

    /** The text of the word if it is a plain unquoted literal, such as a keyword. */
    public @Nullable String literal() {
        return parts.size() == 1 && parts.getFirst() instanceof Text(String text, boolean quoted) && !quoted ? text : null;
    }
}
