package net.exmo.sre.loading;

import com.mojang.logging.LogUtils;
import net.minecraft.Util;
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
    private static final long CONTINUOUS_EPOCH = Util.getMillis();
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
    private static long lastDepartureFrameMs;
    private static float lastDepartureProgress = -1;

    private TrainLoadingPresentation() { }

    /** Monotonic seconds shared across pre-world subscreens, world loading, receiving terrain, and world exit reveal. */
    static float continuousSeconds() {
        return (Util.getMillis() - CONTINUOUS_EPOCH) * 0.001F;
    }

    static boolean isContinuingDeparture() {
        return Util.getMillis() - lastDepartureFrameMs < 900L;
    }

    static float lastDepartureProgress() {
        return isContinuingDeparture() ? lastDepartureProgress : -1;
    }

    static void markDepartureFrame(float progress) {
        lastDepartureFrameMs = Util.getMillis();
        if (progress >= 0) lastDepartureProgress = progress;
    }

    static void clearDepartureChain() {
        lastDepartureFrameMs = 0L;
        lastDepartureProgress = -1;
    }

    static String text(String key, String fallback) {
        return text(key, fallback, false);
    }

    static String text(String key, String fallback, boolean early) {
        if (!early && I18n.exists(key)) return I18n.get(key);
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

    static String stage(int index) {
        return text("loading.stage.starrailexpress." + (index + 1), STAGES[index], true);
    }

    static void startupTips(GuiGraphics graphics, float time, float alpha) {
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        int size = Mth.clamp(height / 37, 7, 26);
        float cycle = time / 4.7F;
        int tip = Mth.floor(cycle);
        float blend = tip == 0 || !MidnightWindowRenderer.motionEnabled() ? 1 : LoadingFx.smoothstep((cycle - tip) * 9);
        int top = (int) (height * 0.92F) - size / 2;
        if (blend < 1) drawTip(graphics, tip - 1, top, size, alpha * (1 - blend), true);
        drawTip(graphics, tip, top, size, alpha * blend, true);
    }

    static void renderDeparture(GuiGraphics graphics, float time, float progress, float punchFlash, String status) {
        renderDeparture(graphics, time, progress, punchFlash, 0, 1, 1, status);
    }

    static void renderDeparture(GuiGraphics graphics, float time, float progress, float punchFlash,
                                float carryLit, float alpha, float scale, String status) {
        if (alpha <= 0.005F) return;
        int w = graphics.guiWidth(), h = graphics.guiHeight(), center = w / 2;
        int bar = barHeight(h), end = h - bar;
        boolean motion = MidnightWindowRenderer.motionEnabled();
        int dial = Math.min(Math.min(w / 2, 560), Math.max(36, Math.round(h * 0.44F)));
        int y = Math.max(bar + 4, (int) (h * 0.15F));
        int pivot = y + dial / 2;
        int size = Mth.clamp(h / 33, 7, 29);

        graphics.fillGradient(0, h / 3, w, end, 0, tint(0x0B0A10, alpha * 0.90F));

        var pose = graphics.pose();
        pose.pushPose();
        if (Math.abs(scale - 1.0F) > 0.001F) {
            pose.translate(center, h * 0.5F, 0);
            pose.scale(scale, scale, 1);
            pose.translate(-center, -h * 0.5F, 0);
        }

        draw(graphics, Sprite.HALO, center - dial * 3 / 4, pivot - dial * 3 / 4, dial * 3 / 2, dial * 3 / 2,
                tint(0x0A090E, alpha * 0.64F));
        spin(graphics, Sprite.OUTER_DIAL, center, pivot, dial, motion ? time * 4.8F : 0, alpha);
        spin(graphics, Sprite.INNER_DIAL, center, pivot, dial, motion ? time * -8.3F : 0, alpha);
        if (progress < 0) {
            spin(graphics, Sprite.ARC, center, pivot, dial, motion ? time * 93 : 16, alpha);
        } else {
            TitleTypographyAssets.percentage(graphics, Math.round(progress * 100),
                    center, pivot - dial / 12, Math.max(9, dial / 6), tint(IVORY, alpha));
        }

        int ticketWidth = Math.min(w * 3 / 4, Math.max(dial * 2, 160));
        int ticketHeight = Math.max(13, Math.min(64, h / 11));
        int ticketY = y + dial + Math.max(2, h / 38);
        int ticketX = center - ticketWidth / 2;
        graphics.fillGradient(ticketX, ticketY, ticketX + ticketWidth, ticketY + ticketHeight,
                tint(0x725239, alpha * 0.91F), tint(0x2B1D20, alpha * 0.95F));
        graphics.renderOutline(ticketX, ticketY, ticketWidth, ticketHeight, tint(0xA8784E, alpha));
        graphics.fill(ticketX + 4, ticketY + 2, ticketX + ticketWidth - 4, ticketY + 3, tint(0x78563B, alpha * 0.58F));

        int count = PUNCH_COUNT, punch = Math.max(5, Math.min(35, ticketHeight - 5));
        float sweep = motion ? (time * 0.59F) % 1.24F - 0.12F : 0.50F;
        int punched = Mth.floor(Math.max(0, progress) * count);
        for (int i = 0; i < count; i++) {
            float fraction = (i + 0.5F) / count;
            int x = ticketX + Math.round(ticketWidth * fraction);
            float pulse = progress < 0 ? Math.max(0, 1 - Math.abs(fraction - sweep) * 8) : i == punched - 1 ? punchFlash : 0;
            int baseColor;
            if (progress < 0) {
                int scanColor = Mth.color(0.43F + pulse * 0.52F, 0.31F + pulse * 0.48F, 0.23F + pulse * 0.23F) | 0xFF000000;
                baseColor = carryLit > 0.01F ? LoadingFx.lerpArgb(carryLit, scanColor, GILT) : scanColor;
            } else {
                baseColor = i < punched ? GILT : 0xFF89694A;
            }
            int cy = ticketY + ticketHeight / 2;
            if (pulse > 0) {
                draw(graphics, Sprite.HALO, x - punch, cy - punch, punch * 2, punch * 2,
                        tint(progress < 0 ? BRASS : EMBER, pulse * 0.94F * alpha));
                if (progress >= 0 && pulse > 0.42F) baseColor = IVORY;
            }
            int tinted = tint(baseColor, alpha);
            if (!draw(graphics, Sprite.PUNCH, x - punch / 2, cy - punch / 2, punch, punch, tinted)) {
                diamond(graphics, x, cy, punch, tinted);
            }
        }
        TitleTypographyAssets.tracked(graphics, status, center, Math.min(end - size - 2, ticketY + ticketHeight + 6),
                size, w * 4 / 5, tint(IVORY, alpha), true);
        pose.popPose();
        tips(graphics, time, alpha);
    }

    private static void spin(GuiGraphics graphics, Sprite sprite, int x, int y, int size, float degrees, float alpha) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.mulPose(new Quaternionf().rotationZ(degrees * Mth.DEG_TO_RAD));
        if (!draw(graphics, sprite, -size / 2, -size / 2, size, size, tint(0xFFFFFF, alpha)) && sprite == Sprite.OUTER_DIAL) {
            graphics.renderOutline(-size / 2, -size / 2, size, size, tint(BRASS, alpha));
        }
        pose.popPose();
    }

    private static void tips(GuiGraphics graphics, float time, float alpha) {
        int w = graphics.guiWidth(), h = graphics.guiHeight(), bar = barHeight(h);
        int size = Mth.clamp(h / 37, 7, 26);
        float cycle = time / 4.7F;
        int tip = Mth.floor(cycle);
        float blend = tip == 0 || !MidnightWindowRenderer.motionEnabled() ? 1 : LoadingFx.smoothstep((cycle - tip) * 9);
        int y = h - bar + Math.max(1, (bar - size) / 2);
        if (blend < 1) drawTip(graphics, tip - 1, y, size, (1 - blend) * alpha, false);
        drawTip(graphics, tip, y, size, blend * alpha, false);
    }

    private static void drawTip(GuiGraphics graphics, int tip, int top, int size, float alpha, boolean early) {
        if (alpha <= 0.005F) return;
        int index = Math.floorMod(tip, TIPS.length), width = graphics.guiWidth();
        TitleTypographyAssets.draw(graphics, text("loading.tip.starrailexpress." + (index + 1), TIPS[index], early),
                width / 2, top, size, width * 4 / 5, tint(IVORY, alpha * 0.88F), true, false);
    }
}
