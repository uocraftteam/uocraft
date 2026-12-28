package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.network.ComputerActionPayload;
import com.github.uocraftteam.uocraft.network.ComputerStatePayload;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** The process table, with a button to end each one. */
final class MonitorWindow extends Window {
    private static final int HEADER = 12;
    private static final int ROW = 13;
    private int first;

    MonitorWindow(Desktop desktop) {
        super(desktop, App.MONITOR, 232, 124);
    }

    private int rows() {
        return Math.max(1, (contentHeight() - HEADER - 12) / ROW);
    }

    private int killX(Font font) {
        return contentX() + contentWidth() - Draw.buttonWidth(font, Draw.text("kill")) - 2;
    }

    @Override
    void drawContent(GuiGraphicsExtractor graphics, Font font, boolean focused, int mouseX, int mouseY) {
        int left = contentX();
        int top = contentY();
        graphics.fill(left, top, left + contentWidth(), top + HEADER, 0xFFC9CFDA);
        graphics.text(font, Draw.text("pid"), left + 3, top + 2, Draw.TEXT, false);
        graphics.text(font, Draw.text("tty"), left + 30, top + 2, Draw.TEXT, false);
        graphics.text(font, Draw.text("command"), left + 52, top + 2, Draw.TEXT, false);

        List<ComputerStatePayload.Process> processes = desktop.state().processes();
        first = Math.clamp(first, 0, Math.max(0, processes.size() - rows()));
        String kill = Draw.text("kill");
        for (int i = first; i < Math.min(processes.size(), first + rows()); i++) {
            ComputerStatePayload.Process process = processes.get(i);
            int y = top + HEADER + (i - first) * ROW;
            if (i % 2 == 1) {
                graphics.fill(left, y, left + contentWidth(), y + ROW, 0xFFD3D8E1);
            }
            graphics.text(font, Integer.toString(process.pid()), left + 3, y + 3, Draw.TEXT, false);
            graphics.text(font, process.tty() == 0 ? "-" : Integer.toString(process.tty()), left + 34, y + 3, Draw.TEXT, false);
            graphics.text(font, Draw.fit(font, process.command(), killX(font) - left - 56), left + 52, y + 3, Draw.TEXT, false);
            Draw.button(graphics, font, kill, killX(font), y,
                    Draw.inside(mouseX, mouseY, killX(font), y, Draw.buttonWidth(font, kill), 12), Draw.LIGHT);
        }
        ComputerStatePayload state = desktop.state();
        String network = state.online()
                ? Draw.text("network", state.peers().size() + 1) + (state.peers().isEmpty() ? "" : ": " + String.join(", ", state.peers()))
                : Draw.text("no_network");
        graphics.text(font, Draw.fit(font, network, contentWidth() - 6), left + 3, top + contentHeight() - 10,
                state.online() ? Draw.MUTED : Draw.DANGER, false);
    }

    @Override
    void click(Font font, double mouseX, double mouseY, boolean doubleClick) {
        List<ComputerStatePayload.Process> processes = desktop.state().processes();
        int top = contentY() + HEADER;
        int index = first + (int) Math.floor((mouseY - top) / ROW);
        if (mouseX >= killX(font) && mouseY >= top && index < processes.size() && index < first + rows()) {
            desktop.send(ComputerActionPayload.Action.KILL, processes.get(index).pid(), "", "");
        }
    }

    @Override
    void scroll(double amount) {
        first -= (int) Math.signum(amount) * 2;
    }
}
