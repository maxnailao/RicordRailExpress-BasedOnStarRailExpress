package io.wifi.starrailexpress.client.gui.screen.ingame;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * 大厅子页共享外壳（月夜列车 · 曜石黄铜 Art-Deco 工艺）。
 */
public final class LobbySubscreenRenderer {
    private LobbySubscreenRenderer() {
    }

    public static void background(GuiGraphics g, int width, int height) {
        UiSurface.backdrop(g, width, height);
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 3, y + 4, x + w + 3, y + h + 4, 0x55000000);
        UiSurface.obsidianPanel(g, x, y, w, h, SRETheme.GOLD, 1.0F);
    }

    public static void header(GuiGraphics g, Font font, int x, int y, int w, String title, String status) {
        UiSurface.brassHeader(g, font, x, y, w, 30,
                title == null ? Component.empty() : Component.literal(title),
                (status == null || status.isEmpty()) ? null : Component.literal(status),
                SRETheme.GOLD);
    }

    public static void section(GuiGraphics g, Font font, int x, int y, int w, String title) {
        UiSurface.sectionTitle(g, font, x + 2, y + 4, Math.max(12, w - 4),
                title == null ? Component.empty() : Component.literal(title),
                SRETheme.GOLD);
    }

    public static void card(GuiGraphics g, int x, int y, int w, int h, boolean active, boolean hovered) {
        UiSurface.controlCard(g, x, y, w, h, hovered ? 0.85F : 0.0F, active, true, SRETheme.GOLD, 1.0F);
    }

    public static void divider(GuiGraphics g, int x, int y, int w) {
        UiSurface.brassRailDivider(g, x, y, w, SRETheme.GOLD, 0.78F);
    }

    public static void footer(GuiGraphics g, Font font, int x, int y, int w, String hint) {
        divider(g, x, y, w);
        if (hint != null && !hint.isEmpty()) {
            g.drawString(font, Component.literal(hint), x + 8, y + 9, LobbyUiTheme.TEXT_FAINT, false);
        }
    }
}
