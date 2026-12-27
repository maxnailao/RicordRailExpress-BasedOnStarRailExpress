package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

public final class CharaFont {
    public static final ResourceLocation UT_FONT = Noellesroles.id("ut_pixel");

    static final String DIRECTIONS = "↑↗→↘↓↙←↖";

    private CharaFont() {}

    public static MutableComponent text(String raw) {
        return Component.literal(raw).withStyle(style -> style.withFont(UT_FONT));
    }

    public static MutableComponent style(Component component) {
        var result = component.plainCopy().setStyle(component.getStyle().withFont(UT_FONT));
        for (var child : component.getSiblings()) result.append(style(child));
        return result;
    }

    static void fit(GuiGraphics graphics, String raw, int left, int top, int width, int color, boolean right) {
        var font = Minecraft.getInstance().font;
        int direction = raw.startsWith("★") && raw.length() > 1 ? DIRECTIONS.indexOf(raw.charAt(1)) : -1;
        var line = text(direction < 0 ? raw : raw.substring(2));
        var star = text("★");
        int indent = direction < 0 ? 0 : font.width(star) + 9;
        int size = font.width(line) + indent;
        float scale = Math.min(1F, (float) width / Math.max(1, size));
        graphics.pose().pushPose();
        graphics.pose().translate(left + (right ? width - size * scale : 0), top + 4 * (1 - scale), 0);
        graphics.pose().scale(scale, scale, 1);
        if (direction >= 0) {
            graphics.drawString(font, star, 0, 0, color, false);
            arrow(graphics, indent - 5, 4, direction, color);
        }
        graphics.drawString(font, line, indent, 0, color, false);
        graphics.pose().popPose();
    }

    private static void arrow(GuiGraphics graphics, int centerX, int centerY, int direction, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(centerX + .5F, centerY + .5F, 0);
        graphics.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(direction / 2 * 90));
        graphics.pose().translate(-.5F, -.5F, 0);
        if (direction % 2 == 0) {
            graphics.fill(0, -3, 1, 4, color);
            for (int step = 1; step <= 2; step++) {
                graphics.fill(-step, step - 3, 1 - step, step - 2, color);
                graphics.fill(step, step - 3, step + 1, step - 2, color);
            }
        } else {
            for (int step = -2; step <= 2; step++) graphics.fill(step, -step, step + 1, 1 - step, color);
            graphics.fill(-1, -2, 3, -1, color);
            graphics.fill(2, -2, 3, 2, color);
        }
        graphics.pose().popPose();
    }
}
