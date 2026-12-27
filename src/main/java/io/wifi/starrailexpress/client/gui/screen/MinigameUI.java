package io.wifi.starrailexpress.client.gui.screen;

import net.exmo.sre.loading.CinemaUiBridge;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * 任务点小游戏共用的绘制工具（已收口至全项目「月夜列车 · 曜石黄铜」纯 2D 视觉体系）。
 */
public final class MinigameUI {

    private MinigameUI() {
    }

    // 统一配色（曜石黄铜 + 高对比语义色）
    public static final int WHITE = SRETheme.IVORY;
    public static final int MUTED = SRETheme.MUTED;
    public static final int GREEN = SRETheme.GREEN;
    public static final int RED = SRETheme.RED;
    public static final int YELLOW = SRETheme.GILT;
    public static final int BLUE = SRETheme.BLUE;
    public static final int PANEL = SRETheme.SURFACE_TOP;
    public static final int PANEL_DARK = SRETheme.OBSIDIAN_DEEP;
    public static final int HEADER = 0xFF2B221D;
    public static final int HEADER_LO = 0xFF17131B;

    /** 屏幕暗化背景（月夜曜石剧场幕布）。 */
    public static void dim(GuiGraphics g, int width, int height) {
        g.fillGradient(0, 0, width, height, 0x88060910, 0xAD100D11);
    }

    /** 圆角实心矩形。 */
    public static void roundRect(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int color) {
        UiSurface.roundRect(g, x1, y1, x2, y2, r, color);
    }

    /** 圆角描边（仅绘制周边一圈，不覆盖内部）。 */
    public static void roundBorder(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int thickness, int color) {
        UiSurface.roundBorder(g, x1, y1, x2, y2, r, thickness, color);
    }

    /** 面板柔和投影。 */
    public static void shadow(GuiGraphics g, int x1, int y1, int x2, int y2, int r) {
        var buf = CinemaUiBridge.quads(g);
        var m = g.pose().last().pose();
        CinemaUiBridge.putVGradient(buf, m, x1, y1 - 2, x2, y1, 0, 0x24000000);
        CinemaUiBridge.putVGradient(buf, m, x1, y2, x2, y2 + 7, 0x54000000, 0);
        CinemaUiBridge.putHGradient(buf, m, x1 - 5, y1, x1, y2, 0, 0x34000000);
        CinemaUiBridge.putHGradient(buf, m, x2, y1, x2 + 5, y2, 0x34000000, 0);
    }

    /** 绘制带标题栏的曜石黄铜 Art-Deco 面板，返回标题栏高度。 */
    public static int panel(GuiGraphics g, int x1, int y1, int x2, int y2, int header) {
        int w = x2 - x1;
        int h = y2 - y1;
        shadow(g, x1, y1, x2, y2, 4);
        UiSurface.obsidianPanel(g, x1, y1, w, h, SRETheme.GOLD, 1.0F);
        if (header > 0 && w > 8) {
            g.fillGradient(x1 + 2, y1 + 2, x2 - 2, y1 + header, HEADER, HEADER_LO);
            UiSurface.brassRailDivider(g, x1 + 10, y1 + header, Math.max(12, w - 20), SRETheme.GOLD, 0.85F);
        }
        return header;
    }

    public static void filledCircle(GuiGraphics g, int cx, int cy, int r, int color) {
        ring(g, cx, cy, r, r + 1, color);
    }

    public static void ring(GuiGraphics g, int cx, int cy, int r, int thickness, int color) {
        if (r < 0 || thickness <= 0) return;
        CinemaUiBridge.putRing(CinemaUiBridge.quads(g), g.pose().last().pose(), cx + 0.5F, cy + 0.5F,
                Math.max(0, r + 0.5F - thickness), r + 0.5F, color, Math.clamp(4 * r, 12, 64));
    }
    /** 黄铜进度条。 */
    public static void progressBar(GuiGraphics g, int x, int y, int w, int h, float value, int color) {
        UiSurface.progressRail(g, x, y, w, h, value, color == BLUE ? SRETheme.GOLD : color);
    }

    public static float easeOut(float t) {
        return SRETheme.easeOutCubic(t);
    }

    /** 0~1 之间的呼吸脉冲，speed 越大越快。 */
    public static float pulse(float time, float speed) {
        return 0.5f + 0.5f * (float) Math.sin(time * speed);
    }

    public static int withAlpha(int color, float alpha) {
        return SRETheme.withAlpha(color, alpha);
    }

    public static int lerpColor(int a, int b, float t) {
        return SRETheme.blendColors(a, b, t);
    }
}
