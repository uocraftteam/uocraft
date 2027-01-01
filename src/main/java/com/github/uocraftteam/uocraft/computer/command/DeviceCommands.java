package com.github.uocraftteam.uocraft.computer.command;

import com.github.uocraftteam.uocraft.computer.Machine;
import com.github.uocraftteam.uocraft.computer.Limits;
import com.github.uocraftteam.uocraft.computer.ShellError;

import java.util.List;

/** What the computer senses and moves in the world. */
final class DeviceCommands {
    private DeviceCommands() {
    }

    static void register() {
        Commands.add("date", context -> {
            context.print(context.machine().date());
            return 0;
        });
        Commands.stateful("redstone", Redstone::new);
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
            int side = context.machine().side(arguments.get(1));
            if (side < 0) {
                context.error(arguments.get(1) + ": unknown side (front back left right top bottom north south east west)");
                return 1;
            }
            if (!set) {
                context.print(Integer.toString(context.machine().redstoneInput(side)));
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
            if (!context.machine().setRedstone(side, power)) {
                return WAIT;
            }
            context.task().charge(25);
            return 0;
        }
    }
}
