package com.github.uocraftteam.uocraft.computer.command;

import com.github.uocraftteam.uocraft.computer.ShellError;
import com.github.uocraftteam.uocraft.computer.kernel.Input;
import com.github.uocraftteam.uocraft.computer.kernel.Terminal;

import java.util.ArrayList;
import java.util.List;

final class ShellCommands {
    private ShellCommands() {
    }

    static void register() {
        Commands.add("true", context -> 0);
        Commands.add(":", context -> 0);
        Commands.add("false", context -> 1);
        Commands.add("test", context -> test(context, context.arguments()));
        Commands.add("[", context -> {
            List<String> arguments = context.arguments();
            if (arguments.isEmpty() || !arguments.getLast().equals("]")) {
                context.error("missing ']'");
                return 2;
            }
            return test(context, arguments.subList(0, arguments.size() - 1));
        });
        Commands.add("read", ShellCommands::read);
        Commands.add("export", context -> {
            for (String argument : context.arguments()) {
                int equals = argument.indexOf('=');
                String name = equals < 0 ? argument : argument.substring(0, equals);
                if (equals >= 0) {
                    context.state().set(name, argument.substring(equals + 1));
                }
                context.state().export(name);
            }
            return 0;
        });
        Commands.add("unset", context -> {
            context.arguments().forEach(context.state()::unset);
            return 0;
        });
        Commands.add("shift", context -> {
            List<String> parameters = context.state().parameters;
            if (parameters.isEmpty()) {
                return 1;
            }
            context.state().parameters = List.copyOf(parameters.subList(1, parameters.size()));
            return 0;
        });
        Commands.add("clear", context -> {
            if (context.io().out() instanceof Terminal terminal) {
                context.kernel().clear(terminal);
            }
            return 0;
        });
        Commands.add("history", context -> {
            List<String> history = context.kernel().history(context.user());
            for (int i = 0; i < history.size(); i++) {
                context.print(String.format("%4d  %s", i + 1, history.get(i)));
            }
            return 0;
        });
        Commands.add("whoami", context -> {
            context.print(context.user().name());
            return 0;
        });
    }

    private static int read(Context context) {
        String line = context.io().in().readLine();
        if (line == Input.WAIT) {
            return Command.WAIT;
        }
        boolean end = line == Input.END;
        List<String> names = new ArrayList<>(context.arguments());
        if (!names.isEmpty() && names.getFirst().equals("-r")) {
            names.removeFirst();
        }
        if (names.isEmpty()) {
            names.add("REPLY");
        }
        String rest = end ? "" : line.strip();
        for (int i = 0; i < names.size(); i++) {
            String value = rest;
            if (i + 1 < names.size()) {
                String[] split = rest.split("\\s+", 2);
                value = split[0];
                rest = split.length > 1 ? split[1] : "";
            }
            context.state().set(names.get(i), value);
        }
        return end ? 1 : 0;
    }

    private static int test(Context context, List<String> arguments) {
        try {
            return evaluate(context, arguments) ? 0 : 1;
        } catch (ShellError e) {
            context.error(e.getMessage());
            return 2;
        }
    }

    private static boolean evaluate(Context context, List<String> arguments) {
        int negations = 0;
        while (negations < arguments.size() - 1 && arguments.get(negations).equals("!")) {
            negations++;
        }
        List<String> expression = arguments.subList(negations, arguments.size());
        boolean result = switch (expression.size()) {
            case 0 -> false;
            case 1 -> !expression.getFirst().isEmpty();
            case 2 -> unary(context, expression.get(0), expression.get(1));
            case 3 -> binary(expression.get(0), expression.get(1), expression.get(2));
            default -> throw new ShellError("too many arguments");
        };
        return result != (negations % 2 == 1);
    }

    private static boolean unary(Context context, String operator, String operand) {
        return switch (operator) {
            case "-z" -> operand.isEmpty();
            case "-n" -> !operand.isEmpty();
            case "-e" -> !operand.isEmpty() && context.files().exists(context.path(operand));
            case "-f" -> !operand.isEmpty() && context.files().isFile(context.path(operand));
            case "-d" -> !operand.isEmpty() && context.files().isDirectory(context.path(operand));
            case "-s" -> !operand.isEmpty() && context.files().isFile(context.path(operand))
                    && !context.files().read(context.path(operand)).isEmpty();
            default -> throw new ShellError(operator + ": unary operator expected");
        };
    }

    private static boolean binary(String left, String operator, String right) {
        return switch (operator) {
            case "=", "==" -> left.equals(right);
            case "!=" -> !left.equals(right);
            case "-eq" -> number(left) == number(right);
            case "-ne" -> number(left) != number(right);
            case "-lt" -> number(left) < number(right);
            case "-le" -> number(left) <= number(right);
            case "-gt" -> number(left) > number(right);
            case "-ge" -> number(left) >= number(right);
            default -> throw new ShellError(operator + ": binary operator expected");
        };
    }

    private static long number(String text) {
        try {
            return Long.parseLong(text.strip());
        } catch (NumberFormatException e) {
            throw new ShellError(text + ": integer expression expected");
        }
    }
}
