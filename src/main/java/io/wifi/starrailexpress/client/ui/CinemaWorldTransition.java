package io.wifi.starrailexpress.client.ui;

import net.exmo.sre.loading.CinemaUiBridge;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** 在世界画面与投票、结算界面交接时绘制车灯和幕布。 */
@Environment(EnvType.CLIENT)
public final class CinemaWorldTransition {
    private static final long DURATION_NS = 620_000_000L;
    private static long veilEndNs;

    private CinemaWorldTransition() {}

    public static void triggerArrivalHeadlampDissolve() {
        veilEndNs = CinemaUiBridge.motionEnabled() ? System.nanoTime() + DURATION_NS : 0L;
    }

    public static boolean isVeilActive() {
        return veilEndNs != 0L && veilEndNs - System.nanoTime() > 0L;
    }

    public static void clear() {
        veilEndNs = 0L;
    }

    public static void renderHudVeil(GuiGraphics g, float partialTick) {
        if (!isVeilActive() || !CinemaUiBridge.motionEnabled()) {
            clear();
            return;
        }
        float remaining = Mth.clamp((veilEndNs - System.nanoTime()) / (float) DURATION_NS, 0F, 1F);
        float opacity = remaining * remaining;
        int w = g.guiWidth();
        int h = g.guiHeight();
        float cx = w * 0.5F;
        float cy = h * 0.5F;
        float radius = h * (0.16F + 0.93F * (1F - opacity));
        g.fill(0, 0, w, h, SRETheme.withAlpha(0xFF090812, 0.82F * opacity));
        CinemaUiBridge.drawCinemaVignette(g, w, h, remaining);
        CinemaUiBridge.fillRadialGlow(g, cx, cy, radius * 1.45F, radius,
                SRETheme.withAlpha(0xFFFFB552, 0.64F * opacity), 0x00E88832, true);
        CinemaUiBridge.fillRadialGlow(g, cx, cy, radius * 0.62F, radius * 0.42F,
                SRETheme.withAlpha(0xFFFFF3D4, opacity), 0x00FFDA86, true);
    }

    public static void renderStopFadeCurtain(GuiGraphics g, float alpha) {
        if (alpha <= 0.005F) return;
        int w = g.guiWidth();
        int h = g.guiHeight();
        int x = w / 2;
        int y = h / 2;
        g.fillGradient(0, 0, w, h, SRETheme.withAlpha(0xFF0A0911, alpha),
                SRETheme.withAlpha(0xFF05050A, alpha));
        int seam = SRETheme.withAlpha(0xFFCB9D58, 0.28F * alpha * alpha);
        g.fill(w / 8, y, x - 7, y + 1, seam);
        g.fill(x + 7, y, w - w / 8, y + 1, seam);
        CinemaUiBridge.drawDiamond(g, x, y, 4, SRETheme.withAlpha(0xFFE9C483, 0.76F * alpha * alpha));
    }
}
