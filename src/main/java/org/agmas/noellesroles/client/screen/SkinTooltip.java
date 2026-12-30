package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.HintText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

final class SkinTooltip {
    private SkinTooltip() {}

    static void render(GuiGraphics graphics, Font font, List<Component> lines, int x, int y) {
        int available = Math.max(x, graphics.guiWidth() - x) - 20;
        int width = Math.clamp(available, 80, HintText.TOOLTIP_W);
        var wrapped = new ArrayList<FormattedCharSequence>(lines.size());
        for (var line : lines) {
            if (font.width(line) <= width) wrapped.add(line.getVisualOrderText());
            else wrapped.addAll(font.split(line, width));
        }
        graphics.renderTooltip(font, wrapped, x, y);
    }
}
