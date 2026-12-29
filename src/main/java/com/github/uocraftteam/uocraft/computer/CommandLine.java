package com.github.uocraftteam.uocraft.computer;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Splits what was typed in the terminal into the stages of a pipeline, with quotes, escapes and redirections. */
final class CommandLine {
    static final int MAX_STAGES = 8;
    /** Pipelines that one line may chain with ";", "&&" and "||". */
    static final int MAX_COMMANDS = 8;

    /** A pipeline and what joins it to the previous one: ";", "&&" or "||". */
    record Command(String joiner, List<Stage> stages) {
    }

    record Stage(List<String> words, @Nullable String redirect, boolean append) {
    }

    static final class SyntaxError extends Exception {
        SyntaxError(String message) {
            super(message, null, false, false);
        }
    }

    private record Token(String text, boolean operator) {
    }

    private CommandLine() {
    }

    static List<Command> parse(String line) throws SyntaxError {
        List<Token> tokens = tokens(line);
        List<Command> commands = new ArrayList<>();
        List<Stage> stages = new ArrayList<>();
        List<String> words = new ArrayList<>();
        String redirect = null;
        boolean append = false;
        String joiner = ";";
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (!token.operator()) {
                words.add(token.text());
            } else if (token.text().startsWith(">")) {
                if (i + 1 >= tokens.size() || tokens.get(i + 1).operator()) {
                    throw new SyntaxError("syntax error near unexpected token 'newline'");
                }
                redirect = tokens.get(++i).text();
                append = token.text().equals(">>");
            } else {
                if (words.isEmpty() || token.text().equals("&")) {
                    throw new SyntaxError("syntax error near unexpected token '" + token.text() + "'");
                }
                stages.add(new Stage(words, redirect, append));
                words = new ArrayList<>();
                redirect = null;
                if (!token.text().equals("|")) {
                    commands.add(new Command(joiner, stages));
                    stages = new ArrayList<>();
                    joiner = token.text();
                }
            }
        }
        if (!words.isEmpty()) {
            stages.add(new Stage(words, redirect, append));
            commands.add(new Command(joiner, stages));
        } else if (redirect != null || !stages.isEmpty() || !joiner.equals(";")) {
            throw new SyntaxError("syntax error: missing command");
        }
        if (commands.size() > MAX_COMMANDS || commands.stream().anyMatch(command -> command.stages().size() > MAX_STAGES)) {
            throw new SyntaxError("command line too long");
        }
        return commands;
    }

    private static List<Token> tokens(String line) throws SyntaxError {
        List<Token> tokens = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean started = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == ' ' || c == '|' || c == '>' || c == ';' || c == '&') {
                if (started) {
                    tokens.add(new Token(word.toString(), false));
                    word.setLength(0);
                    started = false;
                }
                if (c != ' ' && c != ';' && i + 1 < line.length() && line.charAt(i + 1) == c) {
                    tokens.add(new Token("" + c + c, true));
                    i++;
                } else if (c != ' ') {
                    tokens.add(new Token(String.valueOf(c), true));
                }
                continue;
            }
            if (c == '\'' || c == '"') {
                int j = i + 1;
                for (; j < line.length() && line.charAt(j) != c; j++) {
                    if (c == '"' && line.charAt(j) == '\\' && j + 1 < line.length() && "\"\\".indexOf(line.charAt(j + 1)) >= 0) {
                        j++;
                    }
                    word.append(line.charAt(j));
                }
                if (j >= line.length()) {
                    throw new SyntaxError("syntax error: unterminated quoted string");
                }
                i = j;
            } else if (c == '\\' && i + 1 < line.length()) {
                word.append(line.charAt(++i));
            } else if (c == '~' && !started && (i + 1 == line.length() || " /|>;&".indexOf(line.charAt(i + 1)) >= 0)) {
                word.append(VirtualFileSystem.HOME);
            } else {
                word.append(c);
            }
            started = true;
        }
        if (started) {
            tokens.add(new Token(word.toString(), false));
        }
        return tokens;
    }
}
