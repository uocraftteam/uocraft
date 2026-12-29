package com.github.uocraftteam.uocraft.os.fs;

import java.util.Map;

/** The read-only scripts in {@code /usr/share/examples}. */
final class Examples {
    private static final String CHAT = """
            #!/bin/sh
            # Chat between computers of the same server.
            #   sh chat.sh          talks with everybody
            #   sh chat.sh pc-name  talks with one computer
            # Ctrl+D leaves.
            to=${1:-all}
            while true; do recv -s 5000 || break; done &
            listener=$!
            echo "Chat with $to (Ctrl+D leaves)"
            while read line; do
              send $to 5000 "$line"
            done
            kill $listener
            """;

    private static final String SWITCH = """
            #!/bin/sh
            # Remote redstone switch.
            # On the computer next to the lamp:   sh switch.sh listen back
            # On any other computer:              sh switch.sh pc-name on|off
            if [ "$1" = listen ]; then
              side=${2:-back}
              echo "Listening. Redstone on side: $side"
              while true; do
                order=$(recv 7000) || exit 1
                if [ "$order" = on ]; then
                  redstone set $side 15
                elif [ "$order" = off ]; then
                  redstone set $side 0
                fi
                echo "switch: $order"
              done
            elif [ $# -eq 2 ]; then
              send $1 7000 $2
            else
              echo "usage: switch.sh listen [side] | switch.sh host on|off" >&2
              exit 2
            fi
            """;

    private static final String CLOCK = """
            #!/bin/sh
            # A clock: prints the time of the world and pulses redstone once a second.
            #   sh clock.sh [side]
            side=${1:-back}
            n=0
            while true; do
              n=$((n + 1))
              echo "$n  $(date)"
              redstone set $side 15
              sleep 0.5
              redstone set $side 0
              sleep 0.5
            done
            """;

    private static final String BELL = """
            #!/bin/sh
            # School bell: rings and powers redstone when it is called.
            #   sh bell.sh [side]
            # To ring every day at 9:00 and 14:00 add to /etc/crontab:
            #   at 09:00 sh /usr/share/examples/bell.sh
            #   at 14:00 sh /usr/share/examples/bell.sh
            side=${1:-back}
            ring() {
              local tone
              for tone in 12 16 19 24; do
                beep $tone
              done
            }
            redstone set $side 15
            ring
            sleep 2
            redstone set $side 0
            echo "bell at $(sensor time)"
            """;

    private static final String NIGHT = """
            #!/bin/sh
            # A light that turns on at night. Put a redstone lamp on one side.
            #   sh night.sh [side] &
            side=${1:-back}
            while true; do
              case $(sensor hour) in
                19|2?|0|1|2|3|4|5) redstone set $side 15 ;;
                *) redstone set $side 0 ;;
              esac
              sleep 10
            done
            """;

    private static final String WELCOME = """
            #!/bin/sh
            # Greets with a beep when somebody comes close.
            #   sh welcome.sh
            before=0
            while true; do
              now=$(sensor players)
              if [ $now -gt $before ]; then
                beep 19
                echo "Welcome! ($now nearby)"
              fi
              before=$now
              sleep 1
            done
            """;

    private Examples() {
    }

    static void install(Map<String, String> nodes) {
        nodes.put("/usr/share/examples/chat.sh", CHAT);
        nodes.put("/usr/share/examples/switch.sh", SWITCH);
        nodes.put("/usr/share/examples/clock.sh", CLOCK);
        nodes.put("/usr/share/examples/bell.sh", BELL);
        nodes.put("/usr/share/examples/night.sh", NIGHT);
        nodes.put("/usr/share/examples/welcome.sh", WELCOME);
    }
}
