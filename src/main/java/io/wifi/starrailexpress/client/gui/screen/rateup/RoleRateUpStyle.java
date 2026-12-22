package io.wifi.starrailexpress.client.gui.screen.rateup;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

final class RoleRateUpStyle {
    static final int GOLD = SRETheme.GILT;
    static final int MUTED = SRETheme.MUTED;
    private static final ResourceLocation MODIFIER_ICON =
            SRE.watheId("textures/gui/sprites/hud/mood_happy.png");

    private RoleRateUpStyle() {}

    static void drawPanel(GuiGraphics graphics, int width, int height, int left, int top, int right, int bottom) {
        UiSurface.backdrop(graphics, width, height);
        UiSurface.obsidianPanel(graphics, left, top, right - left, bottom - top, SRETheme.GOLD, 1.0F);
    }

    static void drawIcon(GuiGraphics graphics, Object subject, int x, int y) {
        if (subject instanceof SRERole role) {
            int accent = role.color() != 0 ? (0xFF000000 | (role.color() & 0x00FFFFFF)) : SRETheme.GOLD;
            RoleFlagRenderer.drawFramedFlag(graphics, RoleFlagRenderer.resolveRoleSprite(role),
                    x - 2, y - 2, 1, accent, 1.0F, false);
            return;
        }
        UiSurface.safeBlit(graphics, MODIFIER_ICON, x, y, 15, 18, 0f, 0f, 15, 18, 15, 18);
    }
}
