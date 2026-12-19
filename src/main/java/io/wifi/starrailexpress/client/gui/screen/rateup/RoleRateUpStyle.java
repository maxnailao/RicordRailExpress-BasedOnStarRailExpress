package io.wifi.starrailexpress.client.gui.screen.rateup;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

final class RoleRateUpStyle {
    static final int GOLD = 0xFFF0CA70;
    static final int MUTED = 0xFFC8BDA7;
    private static final ResourceLocation MODIFIER_ICON =
            SRE.watheId("textures/gui/sprites/hud/mood_happy.png");

    private RoleRateUpStyle() {}

    static void drawPanel(GuiGraphics graphics, int width, int height, int left, int top, int right, int bottom) {
        graphics.fillGradient(0, 0, width, height, 0xAA0B0905, 0xDD161008);
        graphics.fill(left, top, right, bottom, 0xF221190E);
        graphics.renderOutline(left, top, right - left, bottom - top, 0xFF856332);
    }

    static void drawIcon(GuiGraphics graphics, Object subject, int x, int y) {
        ResourceLocation icon = subject instanceof SRERole role ? HudMoodRenderer.getMoodTextureByTeam(role) : MODIFIER_ICON;
        graphics.blit(icon, x, y, 0f, 0f, 15, 18, 15, 18);
    }
}
