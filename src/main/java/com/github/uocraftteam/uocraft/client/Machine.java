package com.github.uocraftteam.uocraft.client;

/** A machine of the network as the server describes it. */
record Machine(String address, String name, boolean server, boolean up, boolean self, boolean web, boolean ssh) {
    static Machine parse(String line) {
        String[] parts = line.split("\t", -1);
        return new Machine(parts[0], parts[1], parts[2].equals("server"), parts[3].equals("up"),
                parts[4].contains("self,"), parts[4].contains("web,"), parts[4].contains("ssh,"));
    }
}
