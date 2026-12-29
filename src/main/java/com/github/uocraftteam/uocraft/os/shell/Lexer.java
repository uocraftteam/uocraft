package com.github.uocraftteam.uocraft.os.shell;

import com.github.uocraftteam.uocraft.os.Limits;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Cuts the source into tokens, on demand: a {@code $(...)} inside a word is parsed
 * by a new {@link Parser} working on this same lexer.
 */
final class Lexer {
    /** An operator, a word, or the end of the source when both are null. */
    record Token(@Nullable String operator, @Nullable Word word, int start, int end) {
        boolean isEnd() {
            return operator == null && word == null;
        }

        boolean is(String op) {
            return op.equals(operator);
        }
    }

    private static final String METACHARACTERS = " \t\r\n;&|()<>";
    private static final String[] OPERATORS = {"&&", "||", ">>", ">&2", ";;", ";", "&", "|", "(", ")", "<", ">", "\n"};

    final String source;
    private int position;
    /** How deep we are in compound commands and substitutions, to keep the parser from overflowing. */
    int depth;

    Lexer(String source) {
        this.source = source;
    }

    void enter() {
        if (++depth > Limits.MAX_NESTING) {
            throw error("nesting too deep", false);
        }
    }

    int line(int index) {
        int line = 1;
        for (int i = 0; i < Math.min(index, source.length()); i++) {
            if (source.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }

    private ParseException error(String message, boolean incomplete) {
        return new ParseException(message, incomplete, line(position));
    }

    private boolean at(String text) {
        return source.startsWith(text, position);
    }

    private int peek() {
        return position < source.length() ? source.charAt(position) : -1;
    }

    Token next() {
        while (position < source.length()) {
            char c = source.charAt(position);
            if (c == ' ' || c == '\t' || c == '\r') {
                position++;
            } else if (at("\\\n")) {
                position += 2;
            } else if (c == '#') {
                while (position < source.length() && source.charAt(position) != '\n') {
                    position++;
                }
            } else {
                break;
            }
        }
        int start = position;
        if (position >= source.length()) {
            return new Token(null, null, start, start);
        }
        for (String special : new String[]{"2>&1", "1>&2", "2>>", "2>", "1>>", "1>"}) {
            if (at(special)) {
                position += special.length();
                String operator = switch (special) {
                    case "1>&2" -> ">&2";
                    case "1>>" -> ">>";
                    case "1>" -> ">";
                    default -> special;
                };
                return new Token(operator, null, start, position);
            }
        }
        for (String operator : OPERATORS) {
            if (at(operator)) {
                position += operator.length();
                return new Token(operator, null, start, position);
            }
        }
        Word word = word(null);
        return new Token(null, word, start, position);
    }

    /** Reads a word up to a metacharacter, or up to {@code closing} inside {@code ${name:-...}}. */
    private Word word(@Nullable Character closing) {
        List<Word.Part> parts = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        while (position < source.length()) {
            char c = source.charAt(position);
            if (closing != null ? c == closing : METACHARACTERS.indexOf(c) >= 0) {
                break;
            }
            switch (c) {
                case '\'' -> {
                    flush(parts, text, false);
                    int end = source.indexOf('\'', position + 1);
                    if (end < 0) {
                        throw new ParseException("unterminated quoted string", true, line(position));
                    }
                    parts.add(new Word.Text(source.substring(position + 1, end), true));
                    position = end + 1;
                }
                case '"' -> {
                    flush(parts, text, false);
                    position++;
                    quoted(parts, '"');
                }
                case '\\' -> {
                    flush(parts, text, false);
                    if (position + 1 >= source.length()) {
                        throw error("unexpected end of file", true);
                    }
                    char escaped = source.charAt(position + 1);
                    if (escaped != '\n') {
                        parts.add(new Word.Text(String.valueOf(escaped), true));
                    }
                    position += 2;
                }
                case '$' -> {
                    flush(parts, text, false);
                    dollar(parts, false);
                }
                case '`' -> throw error("backquotes are not supported, use $(...)", false);
                default -> {
                    text.append(c);
                    position++;
                }
            }
        }
        flush(parts, text, false);
        return new Word(parts);
    }

    /** The inside of double quotes. */
    private void quoted(List<Word.Part> parts, char closing) {
        StringBuilder text = new StringBuilder();
        boolean empty = true;
        int opened = line(position);
        while (true) {
            int c = peek();
            if (c < 0) {
                throw new ParseException("unterminated quoted string", true, opened);
            }
            if (c == closing) {
                position++;
                break;
            }
            empty = false;
            if (c == '\\' && position + 1 < source.length() && "$\"\\`\n".indexOf(source.charAt(position + 1)) >= 0) {
                if (source.charAt(position + 1) != '\n') {
                    text.append(source.charAt(position + 1));
                }
                position += 2;
            } else if (c == '$') {
                flush(parts, text, true);
                dollar(parts, true);
            } else {
                text.append((char) c);
                position++;
            }
        }
        flush(parts, text, true);
        if (empty) {
            parts.add(new Word.Text("", true));
        }
    }

    private static void flush(List<Word.Part> parts, StringBuilder text, boolean quoted) {
        if (!text.isEmpty()) {
            parts.add(new Word.Text(text.toString(), quoted));
            text.setLength(0);
        }
    }

    private static boolean isNameStart(int c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_';
    }

    static boolean isName(String text) {
        return !text.isEmpty() && isNameStart(text.charAt(0))
                && text.chars().allMatch(c -> isNameStart(c) || c >= '0' && c <= '9');
    }

    private String name() {
        int start = position;
        while (isNameStart(peek()) || position > start && peek() >= '0' && peek() <= '9') {
            position++;
        }
        return source.substring(start, position);
    }

    private void dollar(List<Word.Part> parts, boolean quoted) {
        position++; // The $
        int c = peek();
        if (at("((")) {
            position += 2;
            arithmetic(parts, quoted);
        } else if (c == '(') {
            position++;
            enter();
            Node script = new Parser(this).substitution();
            depth--;
            parts.add(new Word.Substitution(script, quoted));
        } else if (c == '{') {
            position++;
            String name = isNameStart(peek()) ? name() : special();
            Word fallback = null;
            if (at(":-")) {
                position += 2;
                enter();
                fallback = word('}');
                depth--;
            }
            if (peek() != '}') {
                throw error("bad substitution", peek() < 0);
            }
            position++;
            parts.add(new Word.Variable(name, quoted, fallback));
        } else if (isNameStart(c)) {
            parts.add(new Word.Variable(name(), quoted, null));
        } else if (c >= 0 && ("?#$!@*".indexOf(c) >= 0 || c >= '0' && c <= '9')) {
            parts.add(new Word.Variable(special(), quoted, null));
        } else {
            parts.add(new Word.Text("$", quoted));
        }
    }

    private String special() {
        int c = peek();
        if (c < 0 || "?#$!@*0123456789".indexOf(c) < 0) {
            throw error("bad substitution", c < 0);
        }
        position++;
        return String.valueOf((char) c);
    }

    /** Reads up to the matching {@code ))}; variables and substitutions inside are expanded first. */
    private void arithmetic(List<Word.Part> parts, boolean quoted) {
        enter();
        List<Word.Part> expression = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        int open = 0;
        while (true) {
            int c = peek();
            if (c < 0) {
                throw error("missing '))'", true);
            }
            if (c == ')' && open == 0) {
                if (!at("))")) {
                    throw error("missing '))'", position + 1 >= source.length());
                }
                position += 2;
                break;
            }
            if (c == '$') {
                flush(expression, text, true);
                dollar(expression, true);
                continue;
            }
            open += c == '(' ? 1 : c == ')' ? -1 : 0;
            text.append((char) c);
            position++;
        }
        flush(expression, text, true);
        depth--;
        parts.add(new Word.Arithmetic(new Word(expression), quoted));
    }
}
