package com.github.uocraftteam.uocraft.os.shell;

import com.github.uocraftteam.uocraft.os.Limits;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Turns source into a {@link Node} tree. */
public final class Parser {
    private static final Set<String> CLOSERS = Set.of("then", "elif", "else", "fi", "do", "done", "esac", "}");

    private final Lexer lexer;
    private Lexer.@Nullable Token peeked;
    private int lastEnd;

    Parser(Lexer lexer) {
        this.lexer = lexer;
    }

    public static Node.Seq parse(String source) {
        if (source.length() > Limits.MAX_SOURCE) {
            throw new ParseException("script too long", false, 1);
        }
        Parser parser = new Parser(new Lexer(source.replace("\r", "")));
        Node.Seq script = parser.list();
        if (!parser.peek().isEnd()) {
            throw parser.unexpected();
        }
        return script;
    }

    /** The script of a {@code $(...)}, including its closing parenthesis. */
    Node substitution() {
        Node.Seq script = list();
        expect(")");
        return script;
    }

    private Lexer.Token peek() {
        if (peeked == null) {
            peeked = lexer.next();
        }
        return peeked;
    }

    private Lexer.Token take() {
        Lexer.Token token = peek();
        peeked = null;
        lastEnd = token.end();
        return token;
    }

    private @Nullable String peekKeyword() {
        Word word = peek().word();
        return word == null ? null : word.literal();
    }

    private ParseException unexpected() {
        Lexer.Token token = peek();
        if (token.isEnd()) {
            return new ParseException("unexpected end of file", true, lexer.line(lexer.source.stripTrailing().length()));
        }
        String text = lexer.source.substring(token.start(), token.end());
        return new ParseException("syntax error near unexpected token '" + (text.equals("\n") ? "newline" : text) + "'", false, lexer.line(token.start()));
    }

    private void expect(String operator) {
        if (!peek().is(operator)) {
            throw unexpected();
        }
        take();
    }

    private void keyword(String word) {
        if (!word.equals(peekKeyword())) {
            throw unexpected();
        }
        take();
    }

    private void skipNewlines() {
        while (peek().is("\n")) {
            take();
        }
    }

    /** Commands up to the end of the source, a {@code )} or a word that closes a compound command. */
    private Node.Seq list() {
        List<Node.Item> items = new ArrayList<>();
        while (true) {
            skipNewlines();
            Lexer.Token first = peek();
            String keyword = peekKeyword();
            if (first.isEnd() || first.is(")") || first.is(";;") || keyword != null && CLOSERS.contains(keyword)) {
                break;
            }
            Node node = andOr();
            String text = lexer.source.substring(first.start(), Math.max(first.start(), lastEnd)).strip();
            Lexer.Token separator = peek();
            boolean background = separator.is("&");
            boolean separated = background || separator.is(";") || separator.is("\n");
            if (separated) {
                take();
            }
            items.add(new Node.Item(node, background, text));
            if (!separated) {
                break;
            }
        }
        return new Node.Seq(items);
    }

    /** A list that cannot be empty, as in the body of a compound command. */
    private Node.Seq body() {
        Node.Seq list = list();
        if (list.items().isEmpty()) {
            throw unexpected();
        }
        return list;
    }

    private Node andOr() {
        Node first = pipeline();
        List<Node.Link> rest = new ArrayList<>();
        while (peek().is("&&") || peek().is("||")) {
            boolean and = take().is("&&");
            skipNewlines();
            rest.add(new Node.Link(and, pipeline()));
        }
        return rest.isEmpty() ? first : new Node.AndOr(first, rest);
    }

    private Node pipeline() {
        boolean negated = "!".equals(peekKeyword());
        if (negated) {
            take();
        }
        List<Node> stages = new ArrayList<>();
        stages.add(command());
        while (peek().is("|")) {
            take();
            skipNewlines();
            stages.add(command());
        }
        if (stages.size() > Limits.MAX_PIPELINE) {
            throw new ParseException("pipeline too long", false, lexer.line(lastEnd));
        }
        return stages.size() == 1 && !negated ? stages.getFirst() : new Node.Pipeline(stages, negated);
    }

    private Node command() {
        String keyword = peekKeyword();
        Node compound = null;
        if (peek().is("(")) {
            take();
            lexer.enter();
            compound = new Node.Group(body(), true);
            expect(")");
            lexer.depth--;
        } else if (keyword != null) {
            compound = switch (keyword) {
                case "if", "while", "until", "for", "{", "case", "function" -> compound(keyword);
                default -> null;
            };
            if (compound == null && CLOSERS.contains(keyword)) {
                throw unexpected();
            }
        }
        if (compound == null) {
            return simple();
        }
        List<Node.Redirect> redirects = new ArrayList<>();
        while (redirect(redirects)) {
            // One after another
        }
        return redirects.isEmpty() ? compound : new Node.Redirected(compound, redirects);
    }

    private Node compound(String keyword) {
        take();
        lexer.enter();
        Node node = switch (keyword) {
            case "if" -> conditional();
            case "while", "until" -> {
                Node condition = body();
                yield new Node.While(condition, doBlock(), keyword.equals("until"));
            }
            case "for" -> forLoop();
            case "case" -> caseOf();
            case "function" -> {
                String name = peekKeyword();
                if (name == null || !Lexer.isName(name)) {
                    throw unexpected();
                }
                take();
                if (peek().is("(")) {
                    take();
                    expect(")");
                }
                yield function(name);
            }
            default -> {
                Node inside = body();
                keyword("}");
                yield new Node.Group(inside, false);
            }
        };
        lexer.depth--;
        return node;
    }

    private Node conditional() {
        List<Node.Branch> branches = new ArrayList<>();
        Node elseBody = null;
        while (true) {
            Node condition = body();
            keyword("then");
            branches.add(new Node.Branch(condition, body()));
            if ("elif".equals(peekKeyword())) {
                take();
                continue;
            }
            if ("else".equals(peekKeyword())) {
                take();
                elseBody = body();
            }
            keyword("fi");
            return new Node.If(branches, elseBody);
        }
    }

    private Node forLoop() {
        String variable = peekKeyword();
        if (variable == null || !Lexer.isName(variable)) {
            throw unexpected();
        }
        take();
        skipNewlines();
        List<Word> words = null;
        if ("in".equals(peekKeyword())) {
            take();
            words = new ArrayList<>();
            while (peek().word() != null) {
                words.add(take().word());
            }
        }
        if (peek().is(";")) {
            take();
        }
        skipNewlines();
        return new Node.For(variable, words, doBlock());
    }

    private Node caseOf() {
        if (peek().word() == null) {
            throw unexpected();
        }
        Word subject = take().word();
        skipNewlines();
        keyword("in");
        skipNewlines();
        List<Node.Arm> arms = new ArrayList<>();
        while (!"esac".equals(peekKeyword())) {
            if (peek().is("(")) {
                take();
            }
            List<Word> patterns = new ArrayList<>();
            do {
                if (peek().is("|")) {
                    take();
                }
                if (peek().word() == null) {
                    throw unexpected();
                }
                patterns.add(take().word());
            } while (peek().is("|"));
            expect(")");
            arms.add(new Node.Arm(patterns, list()));
            if (!peek().is(";;")) {
                break;
            }
            take();
            skipNewlines();
        }
        keyword("esac");
        return new Node.Case(subject, arms);
    }

    private Node function(String name) {
        skipNewlines();
        if (!peek().is("(") && !"{".equals(peekKeyword())) {
            throw unexpected();
        }
        return new Node.Function(name, command());
    }

    private Node doBlock() {
        keyword("do");
        Node body = body();
        keyword("done");
        return body;
    }

    private boolean redirect(List<Node.Redirect> redirects) {
        String operator = peek().operator();
        if (operator == null) {
            return false;
        }
        switch (operator) {
            case "2>&1", ">&2" -> {
                take();
                redirects.add(new Node.Redirect(operator, null));
            }
            case "<", ">", ">>", "2>", "2>>" -> {
                take();
                if (peek().word() == null) {
                    throw unexpected();
                }
                redirects.add(new Node.Redirect(operator, take().word()));
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private Node simple() {
        List<Node.Assign> assigns = new ArrayList<>();
        List<Word> words = new ArrayList<>();
        List<Node.Redirect> redirects = new ArrayList<>();
        while (true) {
            Word word = peek().word();
            if (word != null) {
                take();
                if (words.isEmpty() && assigns.isEmpty() && redirects.isEmpty() && peek().is("(")) {
                    String name = word.literal();
                    if (name == null || !Lexer.isName(name)) {
                        throw unexpected();
                    }
                    take();
                    expect(")");
                    lexer.enter();
                    Node function = function(name);
                    lexer.depth--;
                    return function;
                }
                Node.Assign assign = words.isEmpty() ? assignment(word) : null;
                if (assign != null) {
                    assigns.add(assign);
                } else {
                    words.add(word);
                }
            } else if (!redirect(redirects)) {
                break;
            }
        }
        if (assigns.isEmpty() && words.isEmpty() && redirects.isEmpty()) {
            throw unexpected();
        }
        return new Node.Simple(assigns, words, redirects);
    }

    private static Node.@Nullable Assign assignment(Word word) {
        if (word.parts().isEmpty() || !(word.parts().getFirst() instanceof Word.Text(String text, boolean quoted)) || quoted) {
            return null;
        }
        int equals = text.indexOf('=');
        if (equals < 0 || !Lexer.isName(text.substring(0, equals))) {
            return null;
        }
        List<Word.Part> value = new ArrayList<>(word.parts().subList(1, word.parts().size()));
        if (equals + 1 < text.length()) {
            value.addFirst(new Word.Text(text.substring(equals + 1), false));
        }
        return new Node.Assign(text.substring(0, equals), new Word(value));
    }
}
