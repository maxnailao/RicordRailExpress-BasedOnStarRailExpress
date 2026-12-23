package io.wifi.starrailexpress.client.gui.screen.roster;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * 职业名单页样式辅助（已统一收口至「月夜列车 · 曜石黄铜」体系）。
 */
final class RoleRosterStyle {
    static final int PANEL_BG = SRETheme.SURFACE_TOP;
    static final int PANEL_BORDER = SRETheme.BORDER;
    static final int ROW_BG = SRETheme.CARD_BG;
    static final int ROW_BG_HOVER = SRETheme.CARD_BG_HOVER;
    static final int ROW_BORDER = SRETheme.CARD_BORDER;
    static final int TITLE = SRETheme.TITLE;
    static final int SUBTITLE = SRETheme.MUTED;
    static final int TEXT = SRETheme.IVORY;
    static final int TEXT_HOVER = SRETheme.GILT;
    static final int ACCENT = SRETheme.GOLD;
    static final int ACCENT_HOVER = SRETheme.GILT;
    static final int MUTED = SRETheme.MUTED;
    static final int ENABLED_GREEN = SRETheme.GREEN;
    static final int DISABLED_RED = SRETheme.RED;

    private RoleRosterStyle() {
    }

    static void renderBackdrop(GuiGraphics g, int width, int height) {
        UiSurface.backdrop(g, width, height);
    }

    static void drawPanel(GuiGraphics g, int x, int y, int w, int h, int bg, int border) {
        if (w >= 90 && h >= 60 && bg == PANEL_BG) {
            UiSurface.obsidianPanel(g, x, y, w, h, SRETheme.GOLD, 1.0F);
            return;
        }
        UiSurface.card(g, x, y, w, h, bg, border, UiSurface.RADIUS_ROW);
    }

    static float easeOutCubic(float t) {
        float f = 1.0F - t;
        return 1.0F - f * f * f;
    }

    static int lerpColor(float t, int a, int b) {
        t = Mth.clamp(t, 0, 1);
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return ((int) Mth.lerp(t, ar, br) << 16)
                | ((int) Mth.lerp(t, ag, bg) << 8)
                | (int) Mth.lerp(t, ab, bb);
    }
}
