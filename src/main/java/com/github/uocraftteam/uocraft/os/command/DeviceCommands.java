package com.github.uocraftteam.uocraft.os.command;

import com.github.uocraftteam.uocraft.os.Host;
import com.github.uocraftteam.uocraft.os.Limits;
import com.github.uocraftteam.uocraft.os.ShellError;

import java.util.List;

/** Network and redstone. */
final class DeviceCommands {
    private static final String NO_NETWORK = "Network is unreachable";

    private DeviceCommands() {
    }

    static void register() {
        Commands.add("hostname", DeviceCommands::hostname);
        Commands.add("date", context -> {
            context.print(context.host().date());
            return 0;
        });
        Commands.add("hosts", context -> {
            online(context);
            context.print(context.host().hostname() + " (this computer)");
            context.host().peers().forEach(context::print);
            return 0;
        });
        Commands.add("send", DeviceCommands::send);
        Commands.stateful("recv", Receive::new);
        Commands.stateful("redstone", Redstone::new);
        Commands.add("sensor", DeviceCommands::sensor);
        Commands.add("beep", DeviceCommands::beep);
    }

    private static int sensor(Context context) {
        List<String> names = List.of("hour", "time", "weather", "light", "players");
        List<String> arguments = context.arguments();
        context.task().charge(10);
        if (arguments.isEmpty()) {
            names.forEach(name -> context.print(name + " " + context.host().sensor(name)));
            return 0;
        }
        String value = names.contains(arguments.getFirst()) ? context.host().sensor(arguments.getFirst()) : null;
        if (value == null) {
            context.error("usage: sensor [hour|time|weather|light|players]");
            return 2;
        }
        context.print(value);
        return 0;
    }

    private static int beep(Context context) {
        int tone = 12;
        if (!context.arguments().isEmpty()) {
            try {
                tone = Integer.parseInt(context.arguments().getFirst());
            } catch (NumberFormatException e) {
                tone = -1;
            }
            if (tone < 0 || tone > 24) {
                context.error("the tone goes from 0 to 24");
                return 1;
            }
        }
        if (!context.host().beep(tone)) {
            return Command.WAIT;
        }
        context.task().charge(25);
        return 0;
    }

    private static int hostname(Context context) {
        if (context.arguments().isEmpty()) {
            context.print(context.host().hostname());
            return 0;
        }
        String error = context.host().setHostname(context.arguments().getFirst());
        if (error != null) {
            context.error(error);
            return 1;
        }
        context.kernel().changed();
        return 0;
    }

    private static void online(Context context) {
        if (!context.host().online()) {
            throw new ShellError(context.name() + ": " + NO_NETWORK);
        }
    }

    private static int port(Context context, String text) {
        try {
            int port = Integer.parseInt(text);
            if (port >= 1 && port <= 65535) {
                return port;
            }
        } catch (NumberFormatException ignored) {
            // Reported below
        }
        throw new ShellError(context.name() + ": " + text + ": invalid port");
    }

    private static int send(Context context) {
        List<String> arguments = context.arguments();
        if (arguments.size() < 3) {
            context.error("usage: send <host|all> <port> <text>");
            return 2;
        }
        online(context);
        String text = String.join(" ", arguments.subList(2, arguments.size()));
        if (text.length() > Limits.MAX_MESSAGE) {
            context.error("Message too long");
            return 1;
        }
        context.task().charge(20);
        String error = context.host().send(arguments.get(0), port(context, arguments.get(1)), text);
        if (error != null) {
            context.error(error);
            return 1;
        }
        return 0;
    }

    /** {@code recv [-s] [-t seconds] port} waits for a message. */
    private static final class Receive implements Command {
        private boolean parsed;
        private boolean sender;
        private long deadline = Long.MAX_VALUE;
        private int port;

        @Override
        public int step(Context context) {
            if (!parsed) {
                List<String> arguments = context.arguments();
                int i = 0;
                for (; i < arguments.size() && arguments.get(i).startsWith("-"); i++) {
                    if (arguments.get(i).equals("-s")) {
                        sender = true;
                    } else if (arguments.get(i).equals("-t") && i + 1 < arguments.size()) {
                        try {
                            double seconds = Math.clamp(Double.parseDouble(arguments.get(++i)), 0, 3600);
                            deadline = context.host().time() + Math.round(seconds * 20);
                        } catch (NumberFormatException e) {
                            context.error("invalid timeout");
                            return 2;
                        }
                    } else {
                        break;
                    }
                }
                if (i != arguments.size() - 1) {
                    context.error("usage: recv [-s] [-t seconds] <port>");
                    return 2;
                }
                port = port(context, arguments.get(i));
                parsed = true;
            }
            online(context);
            Host.Message message = context.host().receive(port);
            if (message == null) {
                return context.host().time() >= deadline ? 1 : WAIT;
            }
            context.state().set("FROM", message.from());
            context.print(sender ? message.from() + ": " + message.text() : message.text());
            context.task().charge(10);
            return 0;
        }
    }

    private static final class Redstone implements Command {
        @Override
        public int step(Context context) {
            List<String> arguments = context.arguments();
            boolean set = arguments.size() == 3 && arguments.getFirst().equals("set");
            if (!set && !(arguments.size() == 2 && arguments.getFirst().equals("get"))) {
                context.error("usage: redstone get <side> | redstone set <side> <0-15>");
                return 2;
            }
            int side = context.host().side(arguments.get(1));
            if (side < 0) {
                context.error(arguments.get(1) + ": unknown side (front back left right top bottom north south east west)");
                return 1;
            }
            if (!set) {
                context.print(Integer.toString(context.host().redstoneInput(side)));
                return 0;
            }
            int power;
            try {
                power = Integer.parseInt(arguments.get(2));
            } catch (NumberFormatException e) {
                power = -1;
            }
            if (power < 0 || power > 15) {
                context.error(arguments.get(2) + ": the power goes from 0 to 15");
                return 1;
            }
            if (!context.host().setRedstone(side, power)) {
                return WAIT;
            }
            context.task().charge(25);
            return 0;
        }
    }
}
