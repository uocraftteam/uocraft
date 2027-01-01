package com.github.uocraftteam.uocraft.computer;

import java.util.Map;

/** The read-only scripts in {@code /usr/share/examples}. */
final class Examples {
    static final String DIRECTORY = "/usr/share/examples";
    private static final String CHAT = """
            #!/bin/sh
            # Chat between computers of the same network.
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

    private Examples() {
    }

    static void install(Map<String, String> nodes) {
        nodes.put(DIRECTORY + "/chat.sh", CHAT);
        nodes.put(DIRECTORY + "/switch.sh", SWITCH);
        nodes.put(DIRECTORY + "/clock.sh", CLOCK);
    }
}
