package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.computer.ComputerRequest;
import com.github.uocraftteam.uocraft.computer.ComputerState;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** What the computer is running, with a button to end each process. */
final class ProcessesWindow extends OsWindow {
    private static final int ROW = 13;
    private static final int KILL = 56;
    private int scrolled;

    ProcessesWindow(OsScreen os) {
        super(os, Icon.PROCESSES, "processes", 290, 130);
    }

    private Area list(Area content) {
        return new Area(content.x(), content.y() + 12, content.width(), content.height() - 12);
    }

    private Area killButton(Area list, int row) {
        return new Area(list.right() - KILL - 5, list.y() + row * ROW, KILL, Theme.BUTTON);
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Area content, int mouseX, int mouseY, boolean focused) {
        int x = content.x() + 4;
        Theme.text(graphics, font, "PID", x, content.y() + 2, Theme.ACCENT);
        Theme.text(graphics, font, translate("processes.user"), x + 30, content.y() + 2, Theme.ACCENT);
        Theme.text(graphics, font, translate("processes.command"), x + 100, content.y() + 2, Theme.ACCENT);

        Area list = list(content);
        graphics.fill(list.x(), list.y(), list.right(), list.bottom(), 0xFF171B21);
        List<ComputerState.Process> processes = os.state().processes();
        int visible = Math.max(1, list.height() / ROW);
        scrolled = Math.clamp(scrolled, 0, Math.max(0, processes.size() - visible));
        for (int i = scrolled; i < Math.min(processes.size(), scrolled + visible); i++) {
            ComputerState.Process process = processes.get(i);
            int y = list.y() + (i - scrolled) * ROW + 2;
            Theme.text(graphics, font, Integer.toString(process.pid()), x, y, Theme.MUTED);
            Theme.text(graphics, font, Theme.fit(font, process.user(), 66), x + 30, y, Theme.TEXT);
            Theme.text(graphics, font, Theme.fit(font, process.command(), list.width() - 104 - KILL - 12), x + 100, y, Theme.TEXT);
            if (process.killable()) {
                Area kill = killButton(list, i - scrolled);
                Theme.button(graphics, font, kill, translate("processes.kill"), kill.contains(mouseX, mouseY));
            }
        }
        Theme.scrollbar(graphics, list, processes.size(), visible, scrolled);
    }

    @Override
    void click(Area content, double x, double y, boolean doubleClick) {
        List<ComputerState.Process> processes = os.state().processes();
        Area list = list(content);
        for (int row = 0; row < Math.max(1, list.height() / ROW) && scrolled + row < processes.size(); row++) {
            ComputerState.Process process = processes.get(scrolled + row);
            if (process.killable() && killButton(list, row).contains(x, y)) {
                send(ComputerRequest.Op.KILL, Integer.toString(process.pid()), "");
            }
        }
    }

    @Override
    void scroll(int lines) {
        scrolled += lines;
    }
}
