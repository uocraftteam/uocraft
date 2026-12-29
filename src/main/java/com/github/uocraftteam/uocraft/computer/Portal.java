package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.block.custom.ComputerBlockEntity;

import java.util.Comparator;
import java.util.List;

/** The page of the server, http://gateway/: the computers that publish a web. */
public final class Portal {
    private static final int MAX_TITLE = 40;

    private Portal() {
    }

    /** One link per computer with a web, with the title of its page. */
    public static List<String> links(Lan lan) {
        return lan.hosts().stream()
                .filter(host -> host.computer() != null && Shell.hasWeb(host.computer()))
                .sorted(Comparator.comparingInt(Lan.Host::address))
                .map(host -> "- [" + title(host.computer(), host.name()) + "](" + host.name() + "/) - " + host.name())
                .toList();
    }

    /** The first "# " line of the page, without what would break the link. */
    private static String title(ComputerBlockEntity computer, String fallback) {
        try {
            for (String line : computer.disk().read(ComputerBlockEntity.WEB_ROOT + "/index.html").split("\n")) {
                if (line.strip().startsWith("# ")) {
                    String title = line.strip().substring(2)
                            .replace('[', ' ').replace(']', ' ').replace('(', ' ').replace(')', ' ').strip();
                    if (!title.isEmpty()) {
                        return title.substring(0, Math.min(title.length(), MAX_TITLE));
                    }
                }
            }
        } catch (FsException ignored) {
            // No page to take a title from
        }
        return fallback;
    }
}
