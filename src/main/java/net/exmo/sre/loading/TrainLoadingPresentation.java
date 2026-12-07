package net.exmo.sre.loading;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;

import static io.wifi.starrailexpress.client.ui.SRETheme.PAPER;

final class TrainLoadingPresentation {
    static final int LETTERBOX = 0xFF08090C;
    private static final String[] STAGES = {"Boarding", "Departure", "Blizzard", "Arrival"};
    private static final String[] TIPS = {"Checking passenger tickets", "Preparing the midnight express",
            "Keep clear of the tracks", "Snowstorm ahead", "Approaching the terminal"};
    private static final float[] STOPS = {0, 0.33F, 0.67F, 1};

    private TrainLoadingPresentation() { }

    static String text(String key, String fallback) {
        return I18n.exists(key) ? I18n.get(key) : fallback;
    }

    static int tint(int color, float alpha) {
        return SRETheme.withAlpha(color, Math.round(255 * LoadingFx.clamp01(alpha)));
    }

    static int barHeight(int height) { return Math.max(1, Math.round(height * 0.10F)); }

    static void letterbox(GuiGraphics graphics, float opening) {
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        int bar = barHeight(height) - Math.round(barHeight(height) * opening);
        if (bar <= 0) return;
        graphics.fill(0, 0, width, bar, LETTERBOX);
        graphics.fill(0, height - bar, width, height, LETTERBOX);
        graphics.fill(0, bar - 1, width, bar, SRETheme.BORDER);
        graphics.fill(0, height - bar, width, height - bar + 1, SRETheme.BORDER);
    }

    static void foreground(GuiGraphics graphics, float time, float progress, float alpha, String status) {
        int width = graphics.guiWidth(), height = graphics.guiHeight(), center = width / 2;
        int rails = Math.max(24, Math.min(Math.round(width * 0.32F), 310));
        int left = center - rails, right = center + rails;
        int bar = barHeight(height), track = height - bar - Math.max(22, Math.round(height * 0.10F));
        int top = bar + Math.max(6, height / 34);
        boolean known = progress >= 0;
        int badge = Mth.clamp(height / 30, 7, 11);
        int heading = Mth.clamp(height / 13, 12, 34);
        graphics.fillGradient(0, height / 2, width, height - bar, 0,
                tint(LETTERBOX, alpha * 0.88F));
        TitleTypographyAssets.draw(graphics, text("screen.starrailexpress.loading.badge", "NO. 001 · MIDNIGHT EXPRESS"),
                center, top, badge, width * 4 / 5, tint(SRETheme.BRASS_BRIGHT, alpha), true, false);
        TitleTypographyAssets.draw(graphics, text("screen.starrailexpress.loading.title", "RICORD RAIL EXPRESS"),
                center, top + badge + 3, heading, width * 4 / 5, tint(PAPER, alpha), true, true);
        graphics.fill(left, track, right + 1, track + 1, tint(SRETheme.BORDER, alpha));
        float sweep = (time * 0.42F) % 1.0F;
        if (known) {
            int end = Math.round(Mth.lerp(progress, left, right));
            if (end > left) graphics.fill(left, track, end, track + 1, tint(SRETheme.BRASS, alpha));
        } else {
            int head = Math.round(Mth.lerp(sweep, left, right));
            for (int step = 4; step >= 0; step--) {
                int start = Math.max(left, head - (step + 1) * 6);
                int end = Math.max(left, head - step * 6);
                if (start < end) graphics.fill(start, track, end, track + 1,
                        tint(SRETheme.BRASS_BRIGHT, alpha * (1 - step * 0.18F)));
            }
        }
        int stationSpace = Math.max(16, rails * 2 / 3 - 6);
        for (int station = 0; station < STOPS.length; station++) {
            float position = STOPS[station];
            int x = Math.round(Mth.lerp(position, left, right));
            boolean lit = known ? progress >= position : Math.abs(sweep - position) < 0.085F;
            float pulse = known ? Math.max(0, 1 - Math.abs(progress - position) * 10)
                    : Math.max(0, 1 - Math.abs(sweep - position) * 12);
            if (pulse > 0) graphics.renderOutline(x - 4, track - 4, 9, 9,
                    tint(SRETheme.BRASS, alpha * pulse * (0.25F + 0.11F * Mth.sin(time * 8))));
            int node = tint(lit ? SRETheme.BRASS_BRIGHT : SRETheme.MUTED, alpha);
            graphics.fill(x - 2, track - 2, x + 3, track + 3, node);
            if (!lit) graphics.fill(x - 1, track - 1, x + 2, track + 2, tint(LETTERBOX, alpha));
            TitleTypographyAssets.draw(graphics, text("loading.stage.starrailexpress." + (station + 1), STAGES[station]),
                    x, track + 7, badge, Math.min(stationSpace, (width - 2 * rails) - 4),
                    tint(lit ? PAPER : SRETheme.MUTED, alpha), true, false);
        }
        if (known) TitleTypographyAssets.draw(graphics, Math.round(progress * 100) + "%", right - 27,
                track - badge - 5, badge, 27, tint(SRETheme.BRASS_BRIGHT, alpha), true, true);
        if (!status.isEmpty() && height >= 120) TitleTypographyAssets.draw(graphics, status, center,
                track - badge - 6, badge, Math.max(20, rails), tint(PAPER, alpha), true, false);
        float tipTime = time / 4.2F;
        int tip = Mth.floor(tipTime);
        float blend = tip == 0 ? 1 : LoadingFx.smoothstep((tipTime - tip) * 12);
        int tipTop = height - bar + Math.max(1, (bar - badge) / 2);
        if (bar >= badge + 1) {
            if (blend < 1) drawTip(graphics, tip - 1, center, tipTop, badge, width, alpha * (1 - blend));
            drawTip(graphics, tip, center, tipTop, badge, width, alpha * blend);
        }
    }

    private static void drawTip(GuiGraphics graphics, int tip, int center, int top, int size, int width, float alpha) {
        int index = tip % TIPS.length;
        TitleTypographyAssets.draw(graphics, text("loading.tip.starrailexpress." + (index + 1), TIPS[index]),
                center, top, size, width * 4 / 5, tint(PAPER, alpha * 0.82F), true, false);
    }
}
