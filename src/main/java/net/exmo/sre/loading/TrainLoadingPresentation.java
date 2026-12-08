package net.exmo.sre.loading;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static net.exmo.sre.loading.CinemaVectorAssets.*;

final class TrainLoadingPresentation {
    static final int PUNCH_COUNT = 14;
    private static final int LETTERBOX = 0xFF100D13;
    private static final String[] STAGES = {"Check-in", "Boarding", "Inspection", "Departure"};
    private static final String[] TIPS = {
            "The last call for boarding echoes through the snow.",
            "The conductor keeps a copy of every ticket.",
            "Someone left a sealed note in the dining car.",
            "Count the lanterns before the station disappears.",
            "The last name on the manifest has been crossed out."
    };

    private static Map<String, String> startupTexts = Map.of();
    private static String startupLanguage;

    private TrainLoadingPresentation() { }

    static String text(String key, String fallback) {
        if (I18n.exists(key)) return I18n.get(key);
        String language = Minecraft.getInstance().options.languageCode;
        if (!language.equals(startupLanguage)) loadStartupTexts(language);
        return startupTexts.getOrDefault(key, fallback);
    }

    private static void loadStartupTexts(String selectedLanguage) {
        startupLanguage = selectedLanguage;
        String bundled = switch (selectedLanguage) {
            case "zh_cn", "zh_tw" -> selectedLanguage;
            default -> "en_us";
        };
        var texts = new HashMap<String, String>();
        try (var file = TrainLoadingPresentation.class.getResourceAsStream("/assets/starrailexpress/lang/" + bundled + ".json")) {
            if (file != null) Language.loadFromJson(file, (key, value) -> {
                if (key.startsWith("screen.starrailexpress.loading.") || key.startsWith("loading.stage.starrailexpress.")
                        || key.startsWith("loading.tip.starrailexpress.")) {
                    texts.put(key, value);
                }
            });
        } catch (IOException | RuntimeException error) {
            LogUtils.getLogger().warn("Cannot read startup loading text for {}", bundled, error);
        }
        startupTexts = Map.copyOf(texts);
    }

    static int tint(int color, float alpha) {
        return (color & 0xFFFFFF) | Math.round(255 * LoadingFx.clamp01(alpha)) << 24;
    }

    static int barHeight(int height) { return Math.max(6, Math.round(height * 0.104F)); }

    static void letterbox(GuiGraphics graphics, float opening) {
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        int bar = Math.round(barHeight(h) * (1 - opening));
        if (bar <= 0) return;
        graphics.fillGradient(0, 0, w, bar, 0xFF08090D, LETTERBOX);
        graphics.fillGradient(0, h - bar, w, h, LETTERBOX, 0xFF08090D);
        graphics.fill(0, bar - 1, w, bar, COPPER);
        graphics.fill(0, h - bar, w, h - bar + 1, COPPER);
        graphics.fill(w / 4, bar - 1, w * 3 / 4, bar, 0xFFA77742);
        graphics.fill(w / 4, h - bar, w * 3 / 4, h - bar + 1, 0xFFA77742);
        for (int x : new int[]{Math.max(4, w / 30), w - Math.max(4, w / 30)}) {
            diamond(graphics, x, bar - 1, 7, GILT);
            diamond(graphics, x, h - bar, 7, GILT);
        }
    }

    static void divider(GuiGraphics graphics, int center, int y, int span, float alpha) {
        graphics.fill(center - span, y, center - 7, y + 1, tint(COPPER, alpha));
        graphics.fill(center + 7, y, center + span, y + 1, tint(COPPER, alpha));
        diamond(graphics, center, y, 9, tint(GILT, alpha));
        diamond(graphics, center - 12, y, 4, tint(BRASS, alpha));
        diamond(graphics, center + 12, y, 4, tint(BRASS, alpha));
    }

    static void diamond(GuiGraphics graphics, int x, int y, int size, int color) {
        if (!draw(graphics, Sprite.DIAMOND, x - size / 2, y - size / 2, size, size, color)) {
            graphics.fill(x - 1, y - 1, x + 2, y + 2, color);
        }
    }

    static void renderBoarding(GuiGraphics graphics, float time, float progress) {
        int w = graphics.guiWidth(), h = graphics.guiHeight(), center = w / 2;
        int bar = barHeight(h), top = bar + Math.max(4, h / 19), end = h - bar;
        int badge = Mth.clamp(h / 36, 7, 29), title = Mth.clamp(h / 11, 13, 102);
        int track = end - Math.max(25, h / 10);
        int rails = Math.max(28, Math.min(Math.round(w * 0.33F), 365));
        int left = center - rails, right = center + rails;
        graphics.fillGradient(0, bar, w, top + badge + title + 28, 0xB0080C14, 0);
        graphics.fillGradient(0, h / 2, w, end, 0, 0xE90A0A10);
        TitleTypographyAssets.tracked(graphics, text("screen.starrailexpress.loading.badge", "NO. 001 · MIDNIGHT EXPRESS"),
                center, top, badge, w * 4 / 5, GILT, true);
        TitleTypographyAssets.tracked(graphics, text("screen.starrailexpress.loading.title", "BOARD THE MIDNIGHT EXPRESS"),
                center, top + badge + 5, title, w * 4 / 5, IVORY, true);
        divider(graphics, center, top + badge + title + 12, Math.min(w / 7, 135), 1);

        int head = Math.round(Mth.lerp(progress, left, right));
        graphics.fill(left, track + 2, right + 1, track + 3, 0xFF2E2422);
        graphics.fill(left, track, right + 1, track + 1, COPPER);
        graphics.fill(left, track, head + 1, track + 1, BRASS);
        draw(graphics, Sprite.HALO, head - 13, track - 13, 26, 26, 0x8BFFC66C);
        diamond(graphics, head, track, 7, IVORY);
        for (int station = 0; station < STAGES.length; station++) {
            float stop = station / 3F;
            int x = Math.round(Mth.lerp(stop, left, right));
            boolean lit = progress >= stop;
            diamond(graphics, x, track, 11, lit ? GILT : COPPER);
            diamond(graphics, x, track, 5, lit ? IVORY : INK);
            TitleTypographyAssets.draw(graphics, text("loading.stage.starrailexpress." + (station + 1), STAGES[station]),
                    x, track + 8, badge, Math.max(18, rails * 2 / 3 - 7), lit ? IVORY : MUTED, true, false);
        }
        TitleTypographyAssets.percentage(graphics, Math.round(progress * 100), center,
                track - badge - 10, badge + 2, GILT);
        tips(graphics, time);
    }

    static void renderDeparture(GuiGraphics graphics, float time, float progress, float punchFlash, String status) {
        int w = graphics.guiWidth(), h = graphics.guiHeight(), center = w / 2;
        int bar = barHeight(h), end = h - bar;
        boolean motion = MidnightWindowRenderer.motionEnabled();
        int dial = Math.min(Math.min(w / 2, 560), Math.max(36, Math.round(h * 0.44F)));
        int y = Math.max(bar + 4, (int) (h * 0.15F));
        int pivot = y + dial / 2;
        int size = Mth.clamp(h / 33, 7, 29);
        graphics.fillGradient(0, h / 3, w, end, 0, 0xE60B0A10);
        draw(graphics, Sprite.HALO, center - dial * 3 / 4, pivot - dial * 3 / 4, dial * 3 / 2, dial * 3 / 2, 0xA20A090E);
        spin(graphics, Sprite.OUTER_DIAL, center, pivot, dial, motion ? time * 4.8F : 0);
        spin(graphics, Sprite.INNER_DIAL, center, pivot, dial, motion ? time * -8.3F : 0);
        if (progress < 0) {
            spin(graphics, Sprite.ARC, center, pivot, dial, motion ? time * 93 : 16);
        } else {
            TitleTypographyAssets.percentage(graphics, Math.round(progress * 100),
                    center, pivot - dial / 12, Math.max(9, dial / 6), IVORY);
        }

        int ticketWidth = Math.min(w * 3 / 4, Math.max(dial * 2, 160));
        int ticketHeight = Math.max(13, Math.min(64, h / 11));
        int ticketY = y + dial + Math.max(2, h / 38);
        int ticketX = center - ticketWidth / 2;
        graphics.fillGradient(ticketX, ticketY, ticketX + ticketWidth, ticketY + ticketHeight, 0xE9725239, 0xF32B1D20);
        graphics.renderOutline(ticketX, ticketY, ticketWidth, ticketHeight, 0xFFA8784E);
        graphics.fill(ticketX + 4, ticketY + 2, ticketX + ticketWidth - 4, ticketY + 3, 0x9478563B);
        int count = PUNCH_COUNT, punch = Math.max(5, Math.min(35, ticketHeight - 5));
        float sweep = motion ? (time * 0.59F) % 1.24F - 0.12F : 0.50F;
        int punched = Mth.floor(Math.max(0, progress) * count);
        for (int i = 0; i < count; i++) {
            float fraction = (i + 0.5F) / count;
            int x = ticketX + Math.round(ticketWidth * fraction);
            float pulse = progress < 0 ? Math.max(0, 1 - Math.abs(fraction - sweep) * 8) : i == punched - 1 ? punchFlash : 0;
            int color = progress < 0 ? Mth.color(0.43F + pulse * 0.52F, 0.31F + pulse * 0.48F, 0.23F + pulse * 0.23F) | 0xFF000000
                    : i < punched ? GILT : 0xFF89694A;
            int cy = ticketY + ticketHeight / 2;
            if (pulse > 0) {
                draw(graphics, Sprite.HALO, x - punch, cy - punch, punch * 2, punch * 2,
                        tint(progress < 0 ? BRASS : EMBER, pulse * 0.94F));
                if (progress >= 0 && pulse > 0.42F) color = IVORY;
            }
            if (!draw(graphics, Sprite.PUNCH, x - punch / 2, cy - punch / 2, punch, punch, color)) {
                diamond(graphics, x, cy, punch, color);
            }
        }
        TitleTypographyAssets.tracked(graphics, status, center, Math.min(end - size - 2, ticketY + ticketHeight + 6),
                size, w * 4 / 5, IVORY, true);
        tips(graphics, time);
    }

    private static void spin(GuiGraphics graphics, Sprite sprite, int x, int y, int size, float degrees) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.mulPose(new Quaternionf().rotationZ(degrees * Mth.DEG_TO_RAD));
        if (!draw(graphics, sprite, -size / 2, -size / 2, size, size, -1) && sprite == Sprite.OUTER_DIAL) {
            graphics.renderOutline(-size / 2, -size / 2, size, size, BRASS);
        }
        pose.popPose();
    }

    private static void tips(GuiGraphics graphics, float time) {
        int w = graphics.guiWidth(), h = graphics.guiHeight(), bar = barHeight(h);
        int size = Mth.clamp(h / 37, 7, 26);
        float cycle = time / 4.7F;
        int tip = Mth.floor(cycle);
        float blend = tip == 0 || !MidnightWindowRenderer.motionEnabled() ? 1 : LoadingFx.smoothstep((cycle - tip) * 9);
        int y = h - bar + Math.max(1, (bar - size) / 2);
        if (blend < 1) drawTip(graphics, tip - 1, y, size, 1 - blend);
        drawTip(graphics, tip, y, size, blend);
    }

    private static void drawTip(GuiGraphics graphics, int tip, int top, int size, float alpha) {
        int index = tip % TIPS.length, width = graphics.guiWidth();
        TitleTypographyAssets.draw(graphics, text("loading.tip.starrailexpress." + (index + 1), TIPS[index]),
                width / 2, top, size, width * 4 / 5, tint(IVORY, alpha * 0.88F), true, false);
    }
}
