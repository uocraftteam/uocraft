package com.github.uocraftteam.uocraft.os.shell;

import org.jspecify.annotations.Nullable;

import java.util.List;

/** The syntax tree of a script. */
public sealed interface Node {
    record Assign(String name, Word value) {
    }

    /** {@code operator} is one of {@code < > >> 2> 2>> 2>&1 >&2}. The target is null for the last two. */
    record Redirect(String operator, @Nullable Word target) {
    }

    record Simple(List<Assign> assigns, List<Word> words, List<Redirect> redirects) implements Node {
    }

    record Pipeline(List<Node> stages, boolean negated) implements Node {
    }

    record Link(boolean and, Node node) {
    }

    record AndOr(Node first, List<Link> rest) implements Node {
    }

    /** {@code text} is the source of the command, used to name processes. */
    record Item(Node node, boolean background, String text) {
    }

    record Seq(List<Item> items) implements Node {
    }

    record Branch(Node condition, Node body) {
    }

    record If(List<Branch> branches, @Nullable Node elseBody) implements Node {
    }

    record While(Node condition, Node body, boolean until) implements Node {
    }

    /** A null list of words means the positional parameters. */
    record For(String variable, @Nullable List<Word> words, Node body) implements Node {
    }

    record Group(Node body, boolean subshell) implements Node {
    }

    record Arm(List<Word> patterns, Node body) {
    }

    record Case(Word subject, List<Arm> arms) implements Node {
    }

    /** A function definition. */
    record Function(String name, Node body) implements Node {
    }

    /** A compound command with redirections, such as {@code done > file}. */
    record Redirected(Node node, List<Redirect> redirects) implements Node {
    }
}
