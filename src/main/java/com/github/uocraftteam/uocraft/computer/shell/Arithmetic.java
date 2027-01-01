package com.github.uocraftteam.uocraft.computer.shell;

import com.github.uocraftteam.uocraft.computer.Limits;
import com.github.uocraftteam.uocraft.computer.ShellError;

import java.util.function.Function;

/** Integer arithmetic of {@code $((...))}. */
public final class Arithmetic {
    private static final String[][] LEVELS = {
            {"||"}, {"&&"}, {"==", "!="}, {"<=", ">=", "<", ">"}, {"+", "-"}, {"*", "/", "%"}};

    private final String text;
    private final Function<String, String> variables;
    private int position;
    private int depth;

    private Arithmetic(String text, Function<String, String> variables) {
        this.text = text;
        this.variables = variables;
    }

    public static long evaluate(String expression, Function<String, String> variables) {
        Arithmetic arithmetic = new Arithmetic(expression, variables);
        arithmetic.skip();
        if (arithmetic.position == expression.length()) {
            return 0;
        }
        long value = arithmetic.binary(0);
        if (arithmetic.position != expression.length()) {
            throw arithmetic.error("syntax error in expression");
        }
        return value;
    }

    private ShellError error(String message) {
        return new ShellError("sh: arithmetic: " + message);
    }

    private void skip() {
        while (position < text.length() && Character.isWhitespace(text.charAt(position))) {
            position++;
        }
    }

    private boolean eat(String operator) {
        if (!text.startsWith(operator, position)) {
            return false;
        }
        position += operator.length();
        skip();
        return true;
    }

    private long binary(int level) {
        if (level == LEVELS.length) {
            return unary();
        }
        long value = binary(level + 1);
        outer:
        while (true) {
            for (String operator : LEVELS[level]) {
                if (eat(operator)) {
                    value = apply(operator, value, binary(level + 1));
                    continue outer;
                }
            }
            return value;
        }
    }

    private long apply(String operator, long a, long b) {
        if (b == 0 && (operator.equals("/") || operator.equals("%"))) {
            throw error("division by zero");
        }
        return switch (operator) {
            case "||" -> a != 0 || b != 0 ? 1 : 0;
            case "&&" -> a != 0 && b != 0 ? 1 : 0;
            case "==" -> a == b ? 1 : 0;
            case "!=" -> a != b ? 1 : 0;
            case "<" -> a < b ? 1 : 0;
            case "<=" -> a <= b ? 1 : 0;
            case ">" -> a > b ? 1 : 0;
            case ">=" -> a >= b ? 1 : 0;
            case "+" -> a + b;
            case "-" -> a - b;
            case "*" -> a * b;
            case "/" -> a / b;
            default -> a % b;
        };
    }

    private long unary() {
        if (++depth > Limits.MAX_NESTING) {
            throw error("expression too deep");
        }
        long value;
        if (eat("-")) {
            value = -unary();
        } else if (eat("+")) {
            value = unary();
        } else if (eat("!")) {
            value = unary() == 0 ? 1 : 0;
        } else if (eat("(")) {
            value = binary(0);
            if (!eat(")")) {
                throw error("missing ')'");
            }
        } else {
            value = operand();
        }
        depth--;
        return value;
    }

    private long operand() {
        int start = position;
        while (position < text.length() && (Character.isLetterOrDigit(text.charAt(position)) || text.charAt(position) == '_')) {
            position++;
        }
        String token = text.substring(start, position);
        skip();
        if (token.isEmpty()) {
            throw error("syntax error in expression");
        }
        if (Lexer.isName(token)) {
            token = variables.apply(token).strip();
            if (token.isEmpty()) {
                return 0;
            }
        }
        try {
            return Long.parseLong(token);
        } catch (NumberFormatException e) {
            throw error(token + ": not a number");
        }
    }
}
