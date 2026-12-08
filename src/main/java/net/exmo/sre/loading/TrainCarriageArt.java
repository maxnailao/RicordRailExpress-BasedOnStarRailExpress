package net.exmo.sre.loading;

import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.Path;
import io.github.humbleui.skija.PathBuilder;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;

import static net.exmo.sre.loading.CinemaVectorAssets.*;

/**
 * High-DPI Skija vector sculpture for the 5 Midnight Express carriages (240x100 logical units, rail at y=99).
 * Window panes are punched transparent so live warm amber lighting, blinds, and mystery sweeps glow behind
 * crisp anti-aliased brass arches, mullions, and velvet drapery.
 */
final class TrainCarriageArt {
    static final int WIDTH = 240;
    static final int HEIGHT = 100;

    private static final int HULL_TOP = 0xFF1D181A;
    private static final int HULL_MID = 0xFF121015;
    private static final int HULL_DEEP = 0xFF08090E;
    private static final int ROOF_RIM = 0xFF332A2C;
    private static final int ROOF_DARK = 0xFF141117;
    private static final int BRASS_DARK = 0xFF6B4F28;
    private static final int BRASS_MID = 0xFFC8963E;
    private static final int BRASS_BRIGHT = 0xFFF3CF82;
    private static final int CLERESTORY_GLOW = 0xDCE5A64A;
    private static final int[] METAL_RAMP = {0xFF6A4C25, 0xFFD9A441, 0xFFF5D48A, 0xFFA27435, 0xFFEBC373};

    private TrainCarriageArt() { }

    static void paintCaboose(Canvas c) {
        paintPassengerShell(c, 48, 232, true, 22.5F, builder -> {
            addArchWindow(builder, 60, 42, 42, 24, 7.5F);
            addArchWindow(builder, 114, 42, 42, 24, 7.5F);
            addArchWindow(builder, 168, 42, 42, 24, 7.5F);
        });
        // Window bezels & mullions
        paintArchWindowFrame(c, 60, 42, 42, 24, 7.5F, true, false);
        paintArchWindowFrame(c, 114, 42, 42, 24, 7.5F, true, false);
        paintArchWindowFrame(c, 168, 42, 42, 24, 7.5F, true, false);

        // Open rear observation balcony (left side, x = 8..50)
        // Curved overhanging balcony roof canopy
        try (var p = new PathBuilder();
             var canopy = p.moveTo(8, 34)
                     .cubicTo(14, 27, 30, 26, 52, 26)
                     .lineTo(52, 34)
                     .lineTo(10, 34)
                     .closePath().detach()) {
            gradientPath(c, canopy, 8, 26, 8, 35, 0, ROOF_RIM, ROOF_DARK, HULL_DEEP);
            stroke(c, canopy, BRASS_DARK, 0.9F);
        }
        line(c, 11, 33.5F, 50, 33.5F, BRASS_BRIGHT, 1.0F);
        // Canopy brass pillar & curved corner bracket
        line(c, 15.5F, 34, 15.5F, 79, BRASS_MID, 1.55F);
        line(c, 14.7F, 34, 14.7F, 79, BRASS_BRIGHT, 0.55F);
        try (var p = new PathBuilder();
             var bracket = p.moveTo(15.5F, 43).quadTo(16, 35, 25, 34.5F).detach()) {
            stroke(c, bracket, BRASS_MID, 0.95F);
        }
        // Balcony floor deck & rear step
        gradientRect(c, 8, 76, 51, 84, 8, 76, 8, 84, HULL_TOP, HULL_DEEP);
        line(c, 8, 76.5F, 50, 76.5F, BRASS_MID, 1.1F);
        gradientRect(c, 11, 84, 24, 88.5F, 11, 84, 11, 88.5F, HULL_MID, HULL_DEEP);
        line(c, 11, 88.2F, 24, 88.2F, BRASS_DARK, 0.85F);

        // Ornate wrought-iron & gilded brass Art-Deco observation railing
        line(c, 10, 60, 48, 60, BRASS_BRIGHT, 1.4F);
        line(c, 10, 62.2F, 48, 62.2F, BRASS_DARK, 0.7F);
        line(c, 10, 74.5F, 48, 74.5F, BRASS_MID, 0.9F);
        for (int i = 0; i < 6; i++) {
            float x = 11.5F + i * 7.0F;
            line(c, x, 60.5F, x, 75.5F, i == 0 ? BRASS_BRIGHT : BRASS_MID, 0.9F);
            if (i < 5) {
                float mx = x + 3.5F;
                try (var p = new PathBuilder();
                     var scroll = p.moveTo(x + 1, 73).quadTo(mx, 63, x + 6, 73).detach()) {
                    stroke(c, scroll, 0xCCBA8B3B, 0.75F);
                }
                diamond(c, mx, 64.5F, 1.25F, 1.8F, BRASS_BRIGHT);
            }
        }
        // Center balcony crest medallion
        circle(c, 29, 68, 4.6F, HULL_DEEP);
        ring(c, 29, 68, 4.4F, BRASS_BRIGHT, 1.0F);
        diamond(c, 29, 68, 2.2F, 2.8F, BRASS_MID);

        // Sculpted rear crimson tail lantern housing (left bracket, center at 11, 55)
        try (var p = new PathBuilder();
             var arm = p.moveTo(15.5F, 56.5F).quadTo(12, 57, 11, 55).detach()) {
            stroke(c, arm, BRASS_MID, 1.1F);
        }
        circle(c, 11, 55, 4.7F, HULL_DEEP);
        ring(c, 11, 55, 4.4F, BRASS_MID, 1.1F);
        // Faceted crimson ruby lens (outer flare drawn dynamically in TrainMenuScene)
        radial(c, 11, 55, 3.2F, 0xFFFF9C88, SIGNAL, 0xFF6B1018);

        paintSkirtCrest(c, 138, 77.5F, "I");
        paintGangway(c, 232);
    }

    static void paintDispatch(Canvas c) {
        paintPassengerShell(c, 8, 232, false, 22.5F, builder -> {
            addArchWindow(builder, 24, 42, 48, 24, 7.5F);
            addArchWindow(builder, 86, 42, 48, 24, 7.5F);
            addArchWindow(builder, 150, 42, 26, 24, 5.5F);
            // Narrow tall leaded glass pane in conductor's side door
            addArchWindow(builder, 194, 41, 16, 25, 4.5F);
        });
        paintArchWindowFrame(c, 24, 42, 48, 24, 7.5F, true, false);
        paintArchWindowFrame(c, 86, 42, 48, 24, 7.5F, true, false);
        paintArchWindowFrame(c, 150, 42, 26, 24, 5.5F, false, false);

        // Conductor's side entry door recessed molding & brass grab rails
        outline(c, 188, 37.5F, 216, 82, BRASS_DARK, 0.9F);
        outline(c, 190, 39, 214, 80.5F, 0x809E7333, 0.55F);
        paintArchWindowFrame(c, 194, 41, 16, 25, 4.5F, false, false);
        line(c, 185.5F, 45, 185.5F, 76, BRASS_MID, 1.1F);
        line(c, 218.5F, 45, 218.5F, 76, BRASS_MID, 1.1F);
        circle(c, 192.5F, 71, 1.25F, BRASS_BRIGHT);

        // Subtle banker's desk lamp silhouette in the second study window
        line(c, 114, 65.5F, 114, 58, 0xCC161012, 1.3F);
        try (var shade = polygon(108.5F, 58.5F, 111.2F, 54.5F, 116.8F, 54.5F, 119.5F, 58.5F);
             var p = pen(0xDD1A1416)) {
            c.drawPath(shade, p);
            stroke(c, shade, BRASS_DARK, 0.55F);
        }

        // Ornate roof brass telegraph mast, insulator crossarm & signal lantern pedestal (lantern center at 154, 13)
        line(c, 154, 22.5F, 154, 6.5F, BRASS_MID, 1.45F);
        line(c, 141, 11.5F, 167, 11.5F, BRASS_BRIGHT, 0.95F);
        circle(c, 142.5F, 10.5F, 1.2F, BRASS_MID);
        circle(c, 165.5F, 10.5F, 1.2F, BRASS_MID);
        line(c, 154, 8, 188, 22, 0x998C6C3B, 0.65F);
        line(c, 154, 8, 120, 22, 0x998C6C3B, 0.65F);
        // Sculpted lantern crown housing (live glowing core rendered dynamically in TrainMenuScene)
        try (var cap = polygon(149, 12, 154, 8.5F, 159, 12); var p = pen(HULL_DEEP)) {
            c.drawPath(cap, p);
            stroke(c, cap, BRASS_BRIGHT, 0.75F);
        }
        circle(c, 154, 14.5F, 4.0F, HULL_DEEP);
        ring(c, 154, 14.5F, 3.8F, BRASS_MID, 0.95F);

        paintSkirtCrest(c, 106, 77.5F, "II");
        paintGangway(c, 0);
        paintGangway(c, 232);
    }

    static void paintDining(Canvas c) {
        paintPassengerShell(c, 8, 232, false, 20.5F, builder -> {
            addArchWindow(builder, 21, 40, 58, 26, 8.5F);
            addArchWindow(builder, 91, 40, 58, 26, 8.5F);
            addArchWindow(builder, 161, 40, 58, 26, 8.5F);
        });
        // 3 Grand panoramic triple-bay salon windows with delicate hanging chandelier silhouettes
        float[] xs = {21, 91, 161};
        for (float wx : xs) {
            paintArchWindowFrame(c, wx, 40, 58, 26, 8.5F, true, true);
            float cx = wx + 29;
            // Delicate Art-Deco chandelier silhouette suspended from window crown
            line(c, cx, 42.5F, cx, 49.5F, 0xDD1A1416, 0.95F);
            line(c, cx - 7, 50.5F, cx + 7, 50.5F, 0xDD2A1E1A, 0.85F);
            for (int d = -1; d <= 1; d++) {
                float lx = cx + d * 6.5F;
                float ly = d == 0 ? 52.0F : 49.8F;
                circle(c, lx, ly, 1.5F, 0xFFFFEAB4);
            }
            // Subtle warm table candle lamp silhouette resting at window sill
            line(c, cx, 65.5F, cx, 61.5F, 0xCC181214, 1.0F);
            try (var lamp = polygon(cx - 3.2F, 61.8F, cx - 1.8F, 58.6F, cx + 1.8F, 58.6F, cx + 3.2F, 61.8F);
                 var p = pen(0xE8FFE09A)) {
                c.drawPath(lamp, p);
                stroke(c, lamp, BRASS_DARK, 0.45F);
            }
        }
        paintSkirtCrest(c, 120, 77.5F, "III");
        paintGangway(c, 0);
        paintGangway(c, 232);
    }

    static void paintSleeper(Canvas c) {
        paintPassengerShell(c, 8, 232, false, 21.5F, builder -> {
            for (int i = 0; i < 4; i++) {
                addArchWindow(builder, 21 + i * 51, 40, 39, 27, 8.0F);
            }
        });
        for (int i = 0; i < 4; i++) {
            float wx = 21 + i * 51;
            paintArchWindowFrame(c, wx, 40, 39, 27, 8.0F, true, false);
            // Wall-sconce brass jewel between compartments
            if (i < 3) {
                float sx = wx + 45;
                diamond(c, sx, 54, 1.6F, 2.5F, BRASS_MID);
                circle(c, sx, 54, 0.7F, BRASS_BRIGHT);
            }
        }
        paintSkirtCrest(c, 120, 77.5F, "IV");
        paintGangway(c, 0);
        paintGangway(c, 232);
    }

    static void paintLocomotive(Canvas c) {
        // Rear gangway coupling on left
        paintGangway(c, 0);

        // Underframe & dark wheel shadow chassis
        gradientRect(c, 10, 77, 224, 87, 10, 77, 10, 87, HULL_MID, HULL_DEEP);

        // 1. Engineer's Cab (left section x = 10..70) with punched window opening
        try (var cabHole = new PathBuilder();
             var cabWindow = addArchWindow(cabHole, 22, 39, 32, 23, 5.5F).detach()) {
            c.save();
            c.clipPath(cabWindow, ClipMode.DIFFERENCE, true);

            // Cab body
            gradientRect(c, 12, 32, 72, 81, 12, 32, 12, 81, HULL_TOP, HULL_MID, HULL_DEEP);
            // Sweeping Art-Deco cab roof with overhanging rear brow
            try (var p = new PathBuilder();
                 var cabRoof = p.moveTo(6, 33)
                         .cubicTo(11, 24, 21, 22, 36, 22)
                         .lineTo(67, 22)
                         .cubicTo(74, 22, 77, 27, 78, 33)
                         .closePath().detach()) {
                gradientPath(c, cabRoof, 10, 22, 10, 33, 0, ROOF_RIM, ROOF_DARK, HULL_DEEP);
                stroke(c, cabRoof, BRASS_DARK, 0.85F);
            }
            line(c, 16, 22.8F, 68, 22.8F, BRASS_BRIGHT, 1.0F);
            line(c, 8, 32.8F, 76, 32.8F, BRASS_MID, 0.9F);
            c.restore();
        }
        paintArchWindowFrame(c, 22, 39, 32, 23, 5.5F, false, false);
        // Subtle cab armrest & vertical brass grab rail
        line(c, 15, 37, 15, 75, BRASS_MID, 1.05F);
        line(c, 62, 37, 62, 75, BRASS_DARK, 0.85F);

        // 2. Sculpted Dreyfuss / Art-Deco Streamlined Boiler & Bullet Nose (x = 68..236)
        try (var p = new PathBuilder();
             var shroud = p.moveTo(68, 31)
                     .lineTo(174, 30.5F)
                     .cubicTo(202, 30.5F, 226, 40, 235.5F, 53.5F)
                     .cubicTo(237.5F, 57, 237.5F, 62, 235, 68.5F)
                     .lineTo(238, 86.5F)
                     .lineTo(214, 86.5F)
                     .lineTo(208, 79.5F)
                     .lineTo(68, 79.5F)
                     .closePath().detach()) {
            gradientPath(c, shroud, 150, 30, 150, 86, 0, 0xFF282123, HULL_TOP, HULL_MID, HULL_DEEP);
            // Subtle upper moonlight cylinder sheen along the boiler spine
            c.save();
            c.clipPath(shroud, true);
            gradientRect(c, 68, 30, 236, 46, 150, 30, 150, 46, 0x555E504B, 0x2639302E, 0x00000000);
            // Sculpted recessed boiler bands
            for (int i = 0; i < 4; i++) {
                float bx = 86 + i * 27;
                line(c, bx, 31, bx, 78, 0xAA06070B, 1.4F);
                line(c, bx + 1.3F, 31.5F, bx + 1.3F, 77.5F, 0x88A37738, 0.75F);
            }
            // Ribbed Art-Deco cowcatcher grille slats at lower front nose
            for (int i = 0; i < 6; i++) {
                float sx = 213 + i * 4.2F;
                line(c, sx, 73, sx + 3.6F, 86.5F, 0xAA05060A, 1.2F);
                line(c, sx + 1.1F, 73.5F, sx + 4.4F, 86.2F, 0x668C6937, 0.55F);
            }
            c.restore();
            stroke(c, shroud, 0xCC5C4526, 0.9F);
        }

        // Sculpted upper crown crest & flared Art-Deco smokestack (CHIMNEY_X = 166)
        try (var p = new PathBuilder();
             var dome = p.moveTo(108, 30.8F)
                     .cubicTo(112, 23.5F, 134, 23.5F, 140, 30.8F)
                     .closePath().detach()) {
            gradientPath(c, dome, 124, 23, 124, 31, 0, ROOF_RIM, HULL_MID);
            stroke(c, dome, BRASS_MID, 0.75F);
        }
        try (var p = new PathBuilder();
             var stack = p.moveTo(159, 31)
                     .lineTo(161, 17.5F)
                     .lineTo(157.5F, 15.2F)
                     .lineTo(174.5F, 15.2F)
                     .lineTo(171, 17.5F)
                     .lineTo(173, 31)
                     .closePath().detach()) {
            gradientPath(c, stack, 158, 15, 174, 15, 0, HULL_DEEP, ROOF_RIM, HULL_MID, HULL_DEEP);
            stroke(c, stack, BRASS_DARK, 0.8F);
        }
        line(c, 157.5F, 15.2F, 174.5F, 15.2F, BRASS_BRIGHT, 1.35F);
        line(c, 160.2F, 19.0F, 171.8F, 19.0F, BRASS_MID, 0.75F);

        // Streamlined top brass spine leading into nose cone
        try (var p = new PathBuilder();
             var spine = p.moveTo(68, 31.2F)
                     .lineTo(174, 31.0F)
                     .cubicTo(201, 31.0F, 221, 39, 231, 49.5F)
                     .detach()) {
            gradientPath(c, spine, 68, 31, 231, 49, 1.35F, METAL_RAMP);
        }

        // Signature Triple Art-Deco Gilded Speed Stripes (sweeping from cab down the nose!)
        for (int s = 0; s < 3; s++) {
            float y = 63.0F + s * 3.6F;
            float weight = s == 1 ? 1.55F : 0.85F;
            try (var p = new PathBuilder();
                 var whisker = p.moveTo(14, y + 6.0F)
                         .lineTo(68, y + 6.0F)
                         .cubicTo(74, y + 6.0F, 77, y, 84, y)
                         .lineTo(192 - s * 2.5F, y)
                         .cubicTo(212 - s * 2, y, 224 - s * 1.5F, y + 3.2F + s * 1.4F, 234.5F - s * 2.2F, 67.5F + s * 3.6F)
                         .detach()) {
                gradientPath(c, whisker, 14, y, 235, y, weight,
                        s == 1 ? METAL_RAMP : new int[]{BRASS_DARK, BRASS_MID, BRASS_BRIGHT, BRASS_MID});
            }
        }

        // Boiler side crest emblem ("NO. 001" diamond medallion)
        diamond(c, 126, 49, 6.0F, 4.0F, HULL_DEEP);
        try (var crest = polygon(120, 49, 126, 45, 132, 49, 126, 53)) {
            stroke(c, crest, BRASS_BRIGHT, 0.9F);
        }
        diamond(c, 126, 49, 2.2F, 1.6F, BRASS_MID);
        line(c, 98, 49, 117, 49, BRASS_DARK, 0.7F);
        line(c, 135, 49, 154, 49, BRASS_DARK, 0.7F);

        // Sculpted Piston Cylinder Box (x = 171..196, y = 75..88)
        try (var p = pen(HULL_DEEP)) {
            c.drawRRect(RRect.makeLTRB(171, 75, 196, 88, 2.5F), p);
        }
        try (var p = pen(BRASS_DARK).setMode(PaintMode.STROKE).setStrokeWidth(0.95F)) {
            c.drawRRect(RRect.makeLTRB(171, 75, 196, 88, 2.5F), p);
        }
        line(c, 173, 78.5F, 194, 78.5F, BRASS_MID, 0.8F);
        line(c, 173, 84.5F, 194, 84.5F, BRASS_DARK, 0.7F);

        // Flush-Mounted Art-Deco Circular Cyclops Headlamp (HEAD_LAMP_X = 228, y = 52)
        circle(c, 228, 52, 7.2F, HULL_DEEP);
        ring(c, 228, 52, 6.7F, BRASS_MID, 1.4F);
        ring(c, 228, 52, 5.1F, BRASS_BRIGHT, 0.8F);
        radial(c, 228.5F, 52, 4.4F, 0xFFFFFDF0, 0xFFFFDF93, 0xFFD9943A);

        // Lower brass cowcatcher trim line
        line(c, 214, 86.2F, 237.5F, 86.2F, BRASS_MID, 1.05F);
    }

    // ── Shared Orient Express Passenger Coach Shell ──────────────────────────

    private interface WindowPuncher {
        void punch(PathBuilder builder);
    }

    private static void paintPassengerShell(Canvas c, float bodyLeft, float bodyRight, boolean rearOpen,
                                            float clerestoryTop, WindowPuncher puncher) {
        // 1. Underframe chassis, battery/air-brake boxes & bogie side-frames (drawn behind/around spinning wheels)
        gradientRect(c, bodyLeft + 2, 79, bodyRight - 2, 86.5F, 0, 79, 0, 86.5F, HULL_MID, HULL_DEEP);
        // Center underframe equipment tanks (between the two bogie trucks)
        try (var p = pen(HULL_DEEP)) {
            c.drawRRect(RRect.makeLTRB(86, 83, 126, 91, 2.2F), p);
            c.drawRRect(RRect.makeLTRB(132, 84, 156, 90.5F, 2.0F), p);
        }
        try (var p = pen(BRASS_DARK).setMode(PaintMode.STROKE).setStrokeWidth(0.75F)) {
            c.drawRRect(RRect.makeLTRB(86, 83, 126, 91, 2.2F), p);
            c.drawRRect(RRect.makeLTRB(132, 84, 156, 90.5F, 2.0F), p);
        }
        // Dual bogie truck equalizer beams
        paintBogieFrame(c, 34, 72);
        paintBogieFrame(c, 174, 212);

        // 2. Clerestory lantern roof (Orient Express signature double roof!)
        float roofLeft = rearOpen ? bodyLeft - 2 : bodyLeft - 4;
        float roofRight = bodyRight + 4;
        float cLeft = rearOpen ? bodyLeft + 10 : bodyLeft + 16;
        float cRight = bodyRight - 16;

        // Upper clerestory lantern dome
        try (var p = new PathBuilder();
             var clerestory = p.moveTo(cLeft, 29.5F)
                     .cubicTo(cLeft + 3, clerestoryTop + 1, cLeft + 9, clerestoryTop, cLeft + 16, clerestoryTop)
                     .lineTo(cRight - 16, clerestoryTop)
                     .cubicTo(cRight - 9, clerestoryTop, cRight - 3, clerestoryTop + 1, cRight, 29.5F)
                     .closePath().detach()) {
            gradientPath(c, clerestory, 120, clerestoryTop, 120, 30, 0, ROOF_RIM, ROOF_DARK, HULL_DEEP);
            stroke(c, clerestory, BRASS_DARK, 0.8F);
        }
        line(c, cLeft + 12, clerestoryTop + 0.5F, cRight - 12, clerestoryTop + 0.5F, BRASS_BRIGHT, 0.9F);
        // Tiny warm glowing amber clerestory slit windows along the upper roof!
        float slitY = clerestoryTop + 3.2F;
        for (float sx = cLeft + 14; sx < cRight - 18; sx += 18) {
            try (var p = pen(CLERESTORY_GLOW)) {
                c.drawRRect(RRect.makeLTRB(sx, slitY, sx + 10.5F, slitY + 2.4F, 0.9F), p);
            }
            outline(c, sx, slitY, sx + 10.5F, slitY + 2.4F, BRASS_DARK, 0.45F);
        }
        // Subtle torpedo roof ventilators
        for (float vx : new float[]{cLeft + 28, (cLeft + cRight) * 0.5F, cRight - 28}) {
            gradientRect(c, vx - 3.5F, clerestoryTop - 2.2F, vx + 3.5F, clerestoryTop + 0.2F,
                    vx, clerestoryTop - 2.2F, vx, clerestoryTop, ROOF_RIM, HULL_DEEP);
            line(c, vx - 3.5F, clerestoryTop - 2.2F, vx + 3.5F, clerestoryTop - 2.2F, BRASS_DARK, 0.6F);
        }

        // Main curved lower roof eave
        try (var p = new PathBuilder();
             var mainRoof = p.moveTo(roofLeft, 36.5F)
                     .cubicTo(roofLeft + 3, 29.5F, roofLeft + 10, 28.5F, roofLeft + 18, 28.5F)
                     .lineTo(roofRight - 18, 28.5F)
                     .cubicTo(roofRight - 10, 28.5F, roofRight - 3, 29.5F, roofRight, 36.5F)
                     .closePath().detach()) {
            gradientPath(c, mainRoof, 120, 28.5F, 120, 36.5F, 0, 0xFF282224, ROOF_DARK, HULL_DEEP);
            stroke(c, mainRoof, BRASS_DARK, 0.8F);
        }
        line(c, roofLeft + 1, 36.0F, roofRight - 1, 36.0F, BRASS_BRIGHT, 1.05F);

        // 3. Main Carriage Hull with Punched Transparent Window Openings!
        try (var holes = new PathBuilder()) {
            puncher.punch(holes);
            try (var windowMask = holes.detach()) {
                c.save();
                c.clipPath(windowMask, ClipMode.DIFFERENCE, true);

                // Deep obsidian-mahogany brushed hull gradient
                gradientRect(c, bodyLeft, 36, bodyRight, 83.5F, 0, 36, 0, 83.5F,
                        HULL_TOP, HULL_MID, 0xFF0C0B10, HULL_DEEP);

                // Subtle vertical recessed panel pilasters at coach ends
                line(c, bodyLeft + 6, 37, bodyLeft + 6, 82, 0x88352A22, 0.8F);
                line(c, bodyRight - 6, 37, bodyRight - 6, 82, 0x88352A22, 0.8F);

                // Upper brass frieze line under roof eaves
                line(c, bodyLeft + 2, 38.2F, bodyRight - 2, 38.2F, 0x998C6934, 0.65F);

                // Continuous Signature Double Gilded Waist Beltline (matches Locomotive speed ribbon!)
                gradientRect(c, bodyLeft, 68.5F, bodyRight, 70.1F, bodyLeft, 69, bodyRight, 69, METAL_RAMP);
                line(c, bodyLeft + 1, 72.2F, bodyRight - 1, 72.2F, BRASS_DARK, 0.75F);
                line(c, bodyLeft + 1, 82.0F, bodyRight - 1, 82.0F, BRASS_MID, 0.9F);

                // Lower skirt Art-Deco recessed frame
                outline(c, bodyLeft + 8, 74.2F, bodyRight - 8, 80.5F, 0x66846233, 0.6F);

                c.restore();
            }
        }
    }

    private static void paintBogieFrame(Canvas c, float x0, float x1) {
        try (var p = new PathBuilder();
             var frame = p.moveTo(x0, 85)
                     .lineTo(x1, 85)
                     .lineTo(x1 - 2, 91.5F)
                     .lineTo(x0 + 2, 91.5F)
                     .closePath().detach()) {
            gradientPath(c, frame, x0, 85, x0, 92, 0, 0xFF1E191B, HULL_DEEP);
            stroke(c, frame, 0x995B4527, 0.75F);
        }
        // Center coil-spring bolster accent
        float mid = (x0 + x1) * 0.5F;
        gradientRect(c, mid - 4, 86, mid + 4, 92.5F, mid, 86, mid, 92.5F, 0xFF3A2D22, HULL_DEEP);
        for (int i = 0; i < 3; i++) {
            line(c, mid - 3, 87.3F + i * 1.8F, mid + 3, 87.3F + i * 1.8F, BRASS_DARK, 0.65F);
        }
    }

    private static PathBuilder addArchWindow(PathBuilder b, float x, float y, float w, float h, float arch) {
        float spring = y + arch;
        b.moveTo(x, y + h)
                .lineTo(x, spring)
                .cubicTo(x, y + arch * 0.18F, x + w * 0.25F, y, x + w * 0.5F, y)
                .cubicTo(x + w * 0.75F, y, x + w, y + arch * 0.18F, x + w, spring)
                .lineTo(x + w, y + h)
                .closePath();
        return b;
    }

    private static void paintArchWindowFrame(Canvas c, float x, float y, float w, float h, float arch,
                                             boolean curtains, boolean tripleBay) {
        float spring = y + arch;
        // Recessed shadow bezel + double brass frame
        try (var pb = new PathBuilder();
             var frame = addArchWindow(pb, x, y, w, h, arch).detach()) {
            stroke(c, frame, HULL_DEEP, 2.4F);
            gradientPath(c, frame, x, y, x, y + h, 1.15F, BRASS_BRIGHT, BRASS_MID, BRASS_DARK, BRASS_MID);
        }
        // Delicate curved Art-Deco transom bar & filigree mullions over the transparent pane
        line(c, x + 0.8F, spring + 1.5F, x + w - 0.8F, spring + 1.5F, 0xCCBA8A3A, 0.65F);
        if (tripleBay) {
            float m1 = x + w * 0.31F;
            float m2 = x + w * 0.69F;
            line(c, m1, y + 2.2F, m1, y + h - 0.5F, 0xCC9A7032, 0.8F);
            line(c, m2, y + 2.2F, m2, y + h - 0.5F, 0xCC9A7032, 0.8F);
            // Tiny decorative crown arch ring in center bay
            ring(c, x + w * 0.5F, spring - 1.4F, 2.4F, 0xAAEEC677, 0.55F);
        } else {
            // Subtle leaded center transom diamond
            diamond(c, x + w * 0.5F, spring - 1.5F, 1.8F, 1.8F, 0xBBEEC677);
        }
        // Subtle draped velvet corner valance curtains (adds immense depth without clutter!)
        if (curtains) {
            float cw = Math.min(8.0F, w * 0.19F);
            float ch = h * 0.68F;
            try (var p = new PathBuilder();
                 var leftDrape = p.moveTo(x + 0.5F, spring + 1.5F)
                         .lineTo(x + cw, spring + 1.5F)
                         .cubicTo(x + cw * 0.72F, spring + ch * 0.55F, x + cw * 0.25F, spring + ch * 0.88F, x + 0.5F, spring + ch)
                         .closePath().detach();
                 var paint = pen(0xAA231217)) {
                c.drawPath(leftDrape, paint);
            }
            try (var p = new PathBuilder();
                 var rightDrape = p.moveTo(x + w - 0.5F, spring + 1.5F)
                         .lineTo(x + w - cw, spring + 1.5F)
                         .cubicTo(x + w - cw * 0.72F, spring + ch * 0.55F, x + w - cw * 0.25F, spring + ch * 0.88F, x + w - 0.5F, spring + ch)
                         .closePath().detach();
                 var paint = pen(0xAA231217)) {
                c.drawPath(rightDrape, paint);
            }
        }
        // Bright brass lower sill lip
        line(c, x - 1.2F, y + h + 0.4F, x + w + 1.2F, y + h + 0.4F, BRASS_BRIGHT, 1.0F);
    }

    private static void paintSkirtCrest(Canvas c, float cx, float cy, String numeral) {
        // Delicate Art-Deco brass cartouche on the lower skirt
        try (var plate = polygon(cx - 12, cy, cx - 8, cy - 3.0F, cx + 8, cy - 3.0F,
                cx + 12, cy, cx + 8, cy + 3.0F, cx - 8, cy + 3.0F);
             var fill = pen(HULL_DEEP)) {
            c.drawPath(plate, fill);
            stroke(c, plate, BRASS_MID, 0.75F);
        }
        diamond(c, cx - 15.5F, cy, 1.4F, 1.4F, BRASS_DARK);
        diamond(c, cx + 15.5F, cy, 1.4F, 1.4F, BRASS_DARK);
        // Crisp geometric Art-Deco Roman numerals (I, II, III, IV)
        float top = cy - 1.65F, bot = cy + 1.65F;
        switch (numeral) {
            case "I" -> {
                line(c, cx, top, cx, bot, BRASS_BRIGHT, 0.85F);
                line(c, cx - 1.4F, top, cx + 1.4F, top, BRASS_BRIGHT, 0.55F);
                line(c, cx - 1.4F, bot, cx + 1.4F, bot, BRASS_BRIGHT, 0.55F);
            }
            case "II" -> {
                for (float dx : new float[]{-1.4F, 1.4F}) line(c, cx + dx, top, cx + dx, bot, BRASS_BRIGHT, 0.8F);
                line(c, cx - 2.6F, top, cx + 2.6F, top, BRASS_BRIGHT, 0.55F);
                line(c, cx - 2.6F, bot, cx + 2.6F, bot, BRASS_BRIGHT, 0.55F);
            }
            case "III" -> {
                for (float dx : new float[]{-2.4F, 0F, 2.4F}) line(c, cx + dx, top, cx + dx, bot, BRASS_BRIGHT, 0.78F);
                line(c, cx - 3.6F, top, cx + 3.6F, top, BRASS_BRIGHT, 0.55F);
                line(c, cx - 3.6F, bot, cx + 3.6F, bot, BRASS_BRIGHT, 0.55F);
            }
            case "IV" -> {
                line(c, cx - 2.6F, top, cx - 2.6F, bot, BRASS_BRIGHT, 0.8F);
                line(c, cx - 3.7F, top, cx - 1.5F, top, BRASS_BRIGHT, 0.55F);
                line(c, cx - 3.7F, bot, cx - 1.5F, bot, BRASS_BRIGHT, 0.55F);
                line(c, cx - 0.5F, top, cx + 1.4F, bot, BRASS_BRIGHT, 0.8F);
                line(c, cx + 3.3F, top, cx + 1.4F, bot, BRASS_BRIGHT, 0.8F);
            }
            default -> diamond(c, cx, cy, 1.8F, 1.8F, BRASS_BRIGHT);
        }
    }

    private static void paintGangway(Canvas c, float x) {
        gradientRect(c, x, 42, x + 8.5F, 79, x, 42, x, 79, 0xFF141115, HULL_DEEP);
        for (int i = 1; i <= 3; i++) {
            line(c, x + i * 2.1F, 43, x + i * 2.1F, 78, 0xFF282022, 0.75F);
        }
        line(c, x, 42.5F, x + 8.5F, 42.5F, BRASS_DARK, 0.7F);
        line(c, x, 78.5F, x + 8.5F, 78.5F, BRASS_DARK, 0.7F);
    }

    // ── Local Skija Drawing Primitives ───────────────────────────────────────

    private static Paint pen(int color) { return new Paint().setAntiAlias(true).setColor(color); }

    private static void line(Canvas c, float x1, float y1, float x2, float y2, int color, float weight) {
        try (var p = pen(color).setStrokeWidth(weight)) { c.drawLine(x1, y1, x2, y2, p); }
    }

    private static void stroke(Canvas c, Path path, int color, float weight) {
        try (var p = pen(color).setMode(PaintMode.STROKE).setStrokeWidth(weight)) { c.drawPath(path, p); }
    }

    private static void circle(Canvas c, float x, float y, float r, int color) {
        try (var p = pen(color)) { c.drawCircle(x, y, r, p); }
    }

    private static void ring(Canvas c, float x, float y, float r, int color, float weight) {
        try (var p = pen(color).setMode(PaintMode.STROKE).setStrokeWidth(weight)) { c.drawCircle(x, y, r, p); }
    }

    private static void outline(Canvas c, float l, float t, float r, float b, int color, float weight) {
        try (var p = pen(color).setMode(PaintMode.STROKE).setStrokeWidth(weight)) {
            c.drawRect(Rect.makeLTRB(l, t, r, b), p);
        }
    }

    private static void diamond(Canvas c, float x, float y, float w, float h, int color) {
        try (var shape = polygon(x - w, y, x, y - h, x + w, y, x, y + h); var p = pen(color)) {
            c.drawPath(shape, p);
        }
    }

    private static Path polygon(float... xy) {
        try (var b = new PathBuilder()) {
            b.moveTo(xy[0], xy[1]);
            for (int i = 2; i < xy.length; i += 2) b.lineTo(xy[i], xy[i + 1]);
            return b.closePath().detach();
        }
    }

    private static void gradientRect(Canvas c, float l, float t, float r, float b,
                                     float x1, float y1, float x2, float y2, int... colors) {
        try (Shader gradient = Shader.makeLinearGradient(x1, y1, x2, y2, colors);
             var p = pen(-1).setShader(gradient)) {
            c.drawRect(Rect.makeLTRB(l, t, r, b), p);
        }
    }

    private static void gradientPath(Canvas c, Path shape, float x1, float y1, float x2, float y2,
                                     float weight, int... colors) {
        try (Shader gradient = Shader.makeLinearGradient(x1, y1, x2, y2, colors);
             var p = pen(-1).setShader(gradient)) {
            if (weight > 0) p.setMode(PaintMode.STROKE).setStrokeWidth(weight);
            c.drawPath(shape, p);
        }
    }

    private static void radial(Canvas c, float x, float y, float radius, int... colors) {
        try (Shader gradient = Shader.makeRadialGradient(x, y, radius, colors);
             var p = pen(-1).setShader(gradient)) {
            c.drawCircle(x, y, radius, p);
        }
    }
}
