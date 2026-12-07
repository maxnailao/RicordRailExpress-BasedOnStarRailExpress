package org.agmas.noellesroles.client.transition;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.color;
import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.smooth;

final class RoleTransitionBanner {
    private final String name;
    private final String goal;
    private final int nameWidth;
    private final int goalWidth;
    private final RoleTransitionPalette palette;
    private final long start;
    private final int duration;
    private final int fadeAt;

    RoleTransitionBanner(SRERole role, Font font, RoleTransitionPalette palette, long start, boolean openingDemo) {
        name = role.getName().getString();
        var roleGoal = role.getGoal();
        goal = roleGoal == null ? "" : roleGoal.getString().replace('\n', ' ').replace('\r', ' ').strip();
        nameWidth = font.width(name);
        goalWidth = font.width(goal);
        this.palette = palette;
        this.start = start;
        duration = openingDemo ? 1500 : 3800;
        fadeAt = openingDemo ? 1130 : 3100;
    }

    boolean finished(long now) {
        return now - start >= duration;
    }

    void render(GuiGraphics graphics, Font font, long now, int minimumY) {
        float time = now - start;
        if (time < 0 || time >= duration) {
            return;
        }
        int width = graphics.guiWidth();
        int x = width / 2;
        int y = Math.max(graphics.guiHeight() * 28 / 100, Math.max(minimumY,
                StatusBarHUD.getInstance().getOccupiedBottomEdge() + 7));
        float enter = smooth(time / 230F);
        float line = smooth((time - 65F) / 240F);
        float body = smooth((time - 115F) / 205F);
        float exit = 1F - smooth((time - fadeAt) / (duration - fadeAt));
        float nameScale = Math.min(2.25F, (width - 24F) / Math.max(1, nameWidth));
        float goalScale = Math.min(1F, (width - 20F) / Math.max(1, goalWidth));
        y += Math.round((1F - enter) * 7F);
        centered(graphics, font, name, nameWidth, x, y, nameScale,
                color(SRETheme.blendColors(palette.accent(), palette.light(), 0.26F), enter * exit));

        int seam = y + Mth.ceil(nameScale * 10F) + 3;
        int length = Math.round(Math.min(88, width / 4) * line);
        if (length > 5) {
            int ink = color(palette.accent(), 0.63F * line * exit);
            graphics.fill(x - length, seam, x - 5, seam + 1, ink);
            graphics.fill(x + 6, seam, x + length + 1, seam + 1, ink);
            for (int row = -3; row <= 3; row++) {
                int span = 3 - Math.abs(row);
                graphics.fill(x - span, seam + row, x + span + 1, seam + row + 1,
                        color(palette.light(), line * exit));
            }
        }
        centered(graphics, font, goal, goalWidth, x, seam + 8 + Math.round((1F - body) * 4F), goalScale,
                color(SRETheme.blendColors(palette.light(), 0xE6E0DB, 0.42F), body * exit));
    }

    static void centered(GuiGraphics graphics, Font font, String text, int textWidth, int x, int y,
            float scale, int color) {
        if (color >>> 24 < 5 || scale <= 0F) {
            return;
        }
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x - textWidth * scale * 0.5F, y, 0F);
        pose.scale(scale, scale, 1F);
        graphics.drawString(font, text, 0, 0, color, true);
        pose.popPose();
    }
}
