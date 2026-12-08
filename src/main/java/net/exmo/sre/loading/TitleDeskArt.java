package net.exmo.sre.loading;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

import static net.exmo.sre.loading.CinemaVectorAssets.*;
import static net.exmo.sre.loading.TrainLoadingPresentation.tint;

final class TitleDeskArt {
    private static final Sprite[] HEROES = {Sprite.TICKET, Sprite.WATCH, Sprite.DOSSIER};
    private static final String[] CAPTIONS = {"BOARDING PASS", "TIMETABLE", "PASSENGER DOSSIER"};

    private TitleDeskArt() { }

    static void hero(GuiGraphics graphics, int index, int x, int y, int w, int h, float lift, float alpha,
                     float mouseX, float mouseY, float time, double watchTime, float extraSeconds) {
        Sprite art = HEROES[index];
        int plate = plateHeight(graphics, h);
        int artHeight = Math.max(6, Math.min(h - plate + 3, (w - 10) * art.height / art.width));
        int artWidth = artHeight * art.width / art.height;
        int center = x + w / 2;
        int labelY = y + h - plate;
        int artBottom = labelY + 2;
        draw(graphics, Sprite.SHADOW, center - artWidth * 5 / 9, artBottom - Math.max(5, artHeight / 5),
                artWidth * 10 / 9, Math.max(8, artHeight / 3), tint(0xFFFFFF, alpha * (0.80F - lift * 0.24F)));
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(center + mouseX * 4, artBottom - artHeight / 2F - lift * 5 + mouseY * 3, 0);
        float scale = 1 + 0.037F * lift;
        pose.scale(scale, scale, 1);
        float tilt = index == 0 ? -3.5F : index == 2 ? 3.1F : -0.9F;
        pose.mulPose(new Quaternionf().rotationZ(tilt * (1 - lift * 0.79F) * Mth.DEG_TO_RAD));
        int left = -artWidth / 2, top = -artHeight / 2;
        if (index == 1 && lift > 0) {
            draw(graphics, Sprite.HALO, -artHeight * 2 / 3, -artHeight * 2 / 3, artHeight * 4 / 3, artHeight * 4 / 3,
                    tint(BRASS, alpha * lift * 0.66F));
        }
        if (index == 2) {
            draw(graphics, Sprite.DOSSIER_BACK, left, top, artWidth, artHeight, tint(-1, alpha));
            draw(graphics, Sprite.INSERT, left + artWidth / 5, top + artHeight / 7 - Math.round(lift * artHeight * 0.15F),
                    artWidth * 7 / 10, artHeight * 8 / 17, tint(-1, alpha));
        }
        if (!draw(graphics, art, left, top, artWidth, artHeight, tint(-1, alpha))) {
            graphics.fillGradient(left, top, left + artWidth, top + artHeight, tint(COPPER, alpha), tint(INK, alpha));
            graphics.renderOutline(left, top, artWidth, artHeight, tint(GILT, alpha));
        }
        if (index == 0) {
            TitleTypographyAssets.tracked(graphics, "BOARDING PASS", left + artWidth * 37 / 100, top + artHeight * 38 / 100,
                    Math.max(6, artHeight / 7), artWidth * 59 / 100, tint(0xFF532E23, alpha), true);
            TitleTypographyAssets.tracked(graphics, "NO. 001", left + artWidth * 37 / 100, top + artHeight * 56 / 100,
                    Math.max(5, artHeight / 11), artWidth * 42 / 100, tint(0xFF81402D, alpha), true);
            if (lift > 0) sheen(graphics, left, top, artWidth, artHeight, time, alpha * lift);
        }
        if (index == 1) {
            float faceX = left + artWidth * 0.5F;
            float faceY = top + artHeight * (88F / 166);
            hand(graphics, faceX, faceY, artHeight * 0.128F, watchTime / 43200, tint(IVORY, alpha), 2);
            hand(graphics, faceX, faceY, artHeight * 0.187F, watchTime / 3600, tint(GILT, alpha), 1);
            hand(graphics, faceX, faceY, artHeight * 0.23F, (watchTime + extraSeconds) / 60, tint(EMBER, alpha), 1);
            TrainLoadingPresentation.diamond(graphics, Math.round(faceX), Math.round(faceY),
                    Math.max(3, artHeight / 24), tint(GILT, alpha));
        }
        if (index == 2 && lift > 0) {
            int halo = artHeight / 2;
            draw(graphics, Sprite.HALO, left + artWidth * 62 / 100 - halo / 2, top + artHeight * 58 / 100 - halo / 2,
                    halo, halo, tint(EMBER, alpha * lift * 0.56F));
        }
        pose.popPose();
    }

    static void nameplate(GuiGraphics graphics, String label, int index, int x, int y, int w, int h,
                          float alpha, float lift, boolean focus) {
        int plate = plateHeight(graphics, h);
        int center = x + w / 2, bottom = y + h, top = bottom - plate;
        int inset = Math.max(2, Math.round(w * (0.12F - 0.04F * lift)));
        int left = x + inset, right = x + w - inset;
        int edge = tint(lift > 0.12F || focus ? BRASS : 0xFF84623F, alpha);
        graphics.fillGradient(left, top, right, bottom, tint(0xFF4D382B, alpha), tint(0xFF1D171B, alpha));
        graphics.renderOutline(left, top, right - left, plate, edge);
        int indexWidth = Math.min(plate + 4, Math.max(12, w / 8));
        int mainSize = Math.max(7, plate * 10 / 20);
        int labelCenter = (left + indexWidth + right) / 2;
        graphics.fill(left + indexWidth, top + 2, left + indexWidth + 1, bottom - 2, tint(COPPER, alpha));
        TitleTypographyAssets.tracked(graphics, "0" + (index + 1), left + indexWidth / 2 + 1, top + (plate - mainSize) / 2,
                mainSize, indexWidth - 4, tint(GILT, alpha), true);
        boolean secondaryLine = plate >= 21 && right - left >= 72;
        TitleTypographyAssets.draw(graphics, label, labelCenter, top + (secondaryLine ? Math.max(2, plate / 12) : (plate - mainSize) / 2),
                mainSize, right - left - indexWidth - 6, tint(IVORY, alpha), true, false);
        if (secondaryLine) {
            TitleTypographyAssets.tracked(graphics, CAPTIONS[index], labelCenter, bottom - Math.max(7, plate / 3),
                    Math.max(5, plate / 4), right - left - indexWidth - 7, tint(MUTED, alpha), true);
        }
        int line = Math.round((right - left - 2) * (0.27F + lift * 0.72F) / 2);
        graphics.fill(center - line, bottom - 1, center + line + 1, bottom, tint(lift > 0.2F ? EMBER : BRASS, alpha));
        if (focus) TrainLoadingPresentation.diamond(graphics, right - 3, top + 3, 5, tint(EMBER, alpha));
    }

    private static int plateHeight(GuiGraphics graphics, int buttonHeight) {
        return Mth.clamp(buttonHeight / 4, 15, Mth.clamp(graphics.guiHeight() / 18, 31, 110));
    }

    private static void sheen(GuiGraphics graphics, int left, int top, int w, int h, float time, float alpha) {
        float sweep = time * 0.71F % 1;
        float opacity = Mth.sin(sweep * Mth.PI) * Math.min(1, alpha);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(left + w * (0.16F + 0.49F * sweep), top + h * 0.5F, 0);
        pose.mulPose(new Quaternionf().rotationZ(0.40F));
        int width = Math.max(2, w / 8), tall = Math.max(4, h * 3 / 4);
        draw(graphics, Sprite.SHEEN, -width / 2, -tall / 2, width, tall, tint(GILT, opacity));
        pose.popPose();
    }

    private static void hand(GuiGraphics graphics, float x, float y, float length, double turns, int color, int width) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.mulPose(new Quaternionf().rotationZ((float) ((turns % 1) * Math.PI * 2)));
        graphics.fill(-width / 2, -Math.round(length), (width + 1) / 2, Math.max(2, Math.round(length * 0.24F)), color);
        pose.popPose();
    }
}
