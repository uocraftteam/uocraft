package com.github.uocraftteam.uocraft.client.os;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** A row of buttons that goes on to more rows if it does not fit. */
final class Toolbar {
    private static final int ROW = 13;

    record Button(String label, int fill, Runnable action) {
        Button(String label, Runnable action) {
            this(label, Draw.LIGHT, action);
        }
    }

    private record Place(Button button, String label, int x, int y, int width) {
    }

    private List<Place> places = List.of();
    private int height;

    /** @return the height the buttons take */
    int layout(Font font, List<Button> buttons, int x, int y, int width) {
        List<Place> laid = new ArrayList<>();
        int left = x + 2;
        int top = y + 2;
        for (Button button : buttons) {
            String label = Draw.fit(font, button.label, width - 12);
            int size = Draw.buttonWidth(font, label);
            if (left > x + 2 && left + size > x + width - 1) {
                left = x + 2;
                top += ROW;
            }
            laid.add(new Place(button, label, left, top, size));
            left += size + 2;
        }
        places = laid;
        height = top - y + ROW + 1;
        return height;
    }

    /** Where the free space after the last button starts. */
    int end() {
        return places.isEmpty() ? 0 : places.getLast().x + places.getLast().width + 2;
    }

    void draw(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
        for (Place place : places) {
            boolean hovered = Draw.inside(mouseX, mouseY, place.x, place.y, place.width, 12);
            Draw.button(graphics, font, place.label, place.x, place.y, hovered, place.button.fill);
            if (hovered && !place.label.equals(place.button.label)) {
                graphics.setTooltipForNextFrame(net.minecraft.network.chat.Component.literal(place.button.label), mouseX, mouseY);
            }
        }
    }

    boolean click(double mouseX, double mouseY) {
        for (Place place : places) {
            if (Draw.inside(mouseX, mouseY, place.x, place.y, place.width, 12)) {
                Draw.clickSound();
                place.button.action.run();
                return true;
            }
        }
        return false;
    }
}
