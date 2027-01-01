package com.github.uocraftteam.uocraft.computer.command;

import com.github.uocraftteam.uocraft.computer.Lan;
import com.github.uocraftteam.uocraft.computer.Limits;
import com.github.uocraftteam.uocraft.computer.Mailboxes;
import com.github.uocraftteam.uocraft.computer.Messenger;
import com.github.uocraftteam.uocraft.computer.kernel.Input;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/** Talking to the other players of the network. */
final class MessageCommands {
    private MessageCommands() {
    }

    static void register() {
        Commands.add("who", context -> {
            Messenger.online(NetworkCommands.network(context)).forEach(online -> context.print(
                    String.format(Locale.ROOT, "%-16s %s", online.name(), online.computer().hostname())));
            return 0;
        });
        Commands.stateful("wall", () -> new Send(0, "usage: wall message",
                (context, lan, text) -> Messenger.chat(lan, context.user(), "", text)));
        Commands.stateful("write", () -> new Send(1, "usage: write player message",
                (context, lan, text) -> Messenger.chat(lan, context.user(), context.arguments().getFirst(), text)));
        Commands.stateful("mail", Mail::new);
    }

    private interface Delivery {
        Messenger.Result send(Context context, Lan lan, String text);
    }

    /** Sends its arguments, or what comes from a pipe if there is no text in them. */
    private static class Send implements Command {
        private final int leading;
        private final String usage;
        private final Delivery delivery;
        private @Nullable StringBuilder text;
        private boolean complete;

        Send(int leading, String usage, Delivery delivery) {
            this.leading = leading;
            this.usage = usage;
            this.delivery = delivery;
        }

        @Override
        public int step(Context context) {
            List<String> arguments = context.arguments();
            if (arguments.size() < leading) {
                throw NetworkCommands.failure(context, usage);
            }
            if (text == null) {
                text = new StringBuilder(String.join(" ", arguments.subList(leading, arguments.size())));
                complete = arguments.size() > leading;
            }
            if (!complete) {
                String line = context.io().in().readLine();
                if (line == Input.WAIT) {
                    return WAIT;
                }
                if (line != Input.END) {
                    if (text.length() < Limits.MAX_MESSAGE) {
                        text.append(text.isEmpty() ? "" : " ").append(line);
                    }
                    return AGAIN;
                }
                complete = true;
            }
            // Asked first, so that waiting for the turn does not look around the network every time
            if (!NetworkCommands.computer(context).canNotify()) {
                return WAIT;
            }
            Messenger.Result result = delivery.send(context, NetworkCommands.scan(context), text.toString());
            if (result == Messenger.Result.EMPTY) {
                throw NetworkCommands.failure(context, usage);
            }
            if (result != Messenger.Result.OK) {
                throw NetworkCommands.failure(context, (leading > 0 ? arguments.getFirst() + ": " : "") + result.message);
            }
            return 0;
        }
    }

    /** {@code mail} reads the mailbox, {@code mail -d} empties it and {@code mail player text} sends. */
    private static final class Mail implements Command {
        private final Send send = new Send(1, "usage: mail | mail -d | mail player message",
                (context, lan, text) -> Messenger.mail(lan, context.user(), context.arguments().getFirst(), text));

        @Override
        public int step(Context context) {
            List<String> arguments = context.arguments();
            if (!arguments.isEmpty() && !arguments.equals(List.of("-d"))) {
                return send.step(context);
            }
            Mailboxes mailboxes = NetworkCommands.network(context).server().mailboxes();
            if (!arguments.isEmpty()) {
                mailboxes.clear(context.user());
                return 0;
            }
            List<Mailboxes.Mail> mails = mailboxes.mail(context.user());
            if (mails.isEmpty()) {
                context.print("No mail for " + context.user().name());
            }
            mails.forEach(mail -> context.print("From " + mail.from() + "  " + mail.date() + "\n  " + mail.text()));
            return 0;
        }
    }
}
