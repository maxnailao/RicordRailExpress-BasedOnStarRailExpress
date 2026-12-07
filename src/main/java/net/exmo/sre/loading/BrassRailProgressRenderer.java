package net.exmo.sre.loading;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Vintage brass railway progress indicator with:
 * <ul>
 *   <li>Tie-marked double brass track & glowing traversed rail;</li>
 *   <li>4 station milestone diamonds that ignite with expanding golden ripple rings as the train passes;</li>
 *   <li>Miniature illuminated express train (locomotive + 3 warm-window carriages) with a forward
 *       headlight light cone and rising chimney steam/ember particles;</li>
 *   <li>Both determinate progress mode (loading / chunk gen) and smooth cruise mode (receiving level).</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
final class BrassRailProgressRenderer {

    private static final int MILESTONE_COUNT = 4;
    private static final float[] MILESTONE_POS = {0.0F, 0.3333F, 0.6667F, 1.0F};
    private static final int PUFF_COUNT = 24;

    private final float[] rippleAge = new float[MILESTONE_COUNT];
    private final boolean[] milestoneLit = new boolean[MILESTONE_COUNT];

    private final float[] puffX = new float[PUFF_COUNT];
    private final float[] puffY = new float[PUFF_COUNT];
    private final float[] puffVx = new float[PUFF_COUNT];
    private final float[] puffVy = new float[PUFF_COUNT];
    private final float[] puffAge = new float[PUFF_COUNT];
    private final float[] puffLife = new float[PUFF_COUNT];
    private final boolean[] puffEmber = new boolean[PUFF_COUNT];
    private int puffCursor = 0;
    private float puffSpawnAccum = 0.0F;
    private int randState = 0x2468ACE;

    private float animTime = 0.0F;
    private float cruisePhase = 0.0F;

    BrassRailProgressRenderer() {
        reset();
    }

    void reset() {
        animTime = 0.0F;
        cruisePhase = 0.0F;
        puffSpawnAccum = 0.0F;
        for (int i = 0; i < MILESTONE_COUNT; i++) {
            rippleAge[i] = -1.0F;
            milestoneLit[i] = false;
        }
        for (int i = 0; i < PUFF_COUNT; i++) {
            puffAge[i] = -1.0F;
        }
    }

    /**
     * Updates steam/ember particles, milestone ripples, and cruise motion.
     *
     * @param dt          frame delta seconds
     * @param determinate true for real 0..1 progress, false for continuous cruise
     * @param progress    0..1 current display progress (used in determinate mode)
     * @param x0          left track X
     * @param x1          right track X
     * @param railY       track Y
     */
    void update(float dt, boolean determinate, float progress, float x0, float x1, float railY) {
        if (dt <= 0.0F) {
            return;
        }
        animTime += dt;

        float headT;
        if (determinate) {
            headT = LoadingFx.clamp01(progress);
            for (int i = 0; i < MILESTONE_COUNT; i++) {
                boolean shouldLit = headT >= MILESTONE_POS[i] - 0.008F && (i > 0 || headT > 0.01F);
                if (shouldLit && !milestoneLit[i]) {
                    milestoneLit[i] = true;
                    rippleAge[i] = 0.0F;
                }
            }
        } else {
            float prev = cruisePhase;
            cruisePhase = (cruisePhase + dt * 0.28F) % 1.0F;
            if (cruisePhase < prev) {
                for (int i = 0; i < MILESTONE_COUNT; i++) {
                    milestoneLit[i] = false;
                }
            }
            // Cruise spans slightly beyond ends so the locomotive glides cleanly in and out
            headT = Mth.lerp(LoadingFx.easeInOutCubic(cruisePhase), -0.06F, 1.06F);
            for (int i = 0; i < MILESTONE_COUNT; i++) {
                if (!milestoneLit[i] && headT >= MILESTONE_POS[i]) {
                    milestoneLit[i] = true;
                    rippleAge[i] = 0.0F;
                }
            }
        }

        // Advance milestone ripples
        for (int i = 0; i < MILESTONE_COUNT; i++) {
            if (rippleAge[i] >= 0.0F) {
                rippleAge[i] += dt;
                if (rippleAge[i] > 0.95F) {
                    rippleAge[i] = -1.0F;
                }
            }
        }

        // Spawn chimney steam & occasional golden spark from locomotive
        float headX = Mth.lerp(headT, x0, x1);
        float chimneyX = headX - 5.0F;
        float chimneyY = railY - 10.5F;
        puffSpawnAccum += dt * 26.0F;
        while (puffSpawnAccum >= 1.0F) {
            puffSpawnAccum -= 1.0F;
            if (headX >= x0 - 16.0F && headX <= x1 + 16.0F) {
                spawnPuff(chimneyX, chimneyY);
            }
        }

        // Integrate puffs
        for (int i = 0; i < PUFF_COUNT; i++) {
            if (puffAge[i] < 0.0F) {
                continue;
            }
            puffAge[i] += dt;
            if (puffAge[i] >= puffLife[i]) {
                puffAge[i] = -1.0F;
                continue;
            }
            puffX[i] += puffVx[i] * dt;
            puffY[i] += puffVy[i] * dt;
            puffVx[i] -= 18.0F * dt;
            puffVy[i] -= (puffEmber[i] ? 6.0F : 12.0F) * dt;
        }
    }

    private void spawnPuff(float x, float y) {
        int idx = puffCursor;
        puffCursor = (puffCursor + 1) % PUFF_COUNT;
        randState ^= (randState << 13);
        randState ^= (randState >>> 17);
        randState ^= (randState << 5);
        float r1 = ((randState & 0xFFFF) / 65535.0F);
        float r2 = (((randState >>> 16) & 0x7FFF) / 32767.0F);

        puffX[idx] = x;
        puffY[idx] = y;
        puffVx[idx] = -24.0F - r1 * 28.0F;
        puffVy[idx] = -9.0F - r2 * 14.0F;
        puffAge[idx] = 0.0F;
        puffEmber[idx] = (idx % 4 == 0);
        puffLife[idx] = puffEmber[idx] ? (0.45F + r1 * 0.35F) : (0.55F + r2 * 0.45F);
    }

    /**
     * Renders the brass railway, milestones, miniature illuminated train, headlight beam,
     * chimney smoke/sparks, and optional milestone station labels.
     *
     * @param finishFlash 0..1 surge flash when reaching 100% completion
     */
    void render(GuiGraphics g, Font font,
                float x0, float x1, float railY,
                boolean determinate, float progress,
                float alpha, float finishFlash,
                String[] milestoneLabels) {
        if (alpha <= 0.01F || x1 <= x0 + 20.0F) {
            return;
        }
        Matrix4f m = g.pose().last().pose();
        float headT = determinate
                ? LoadingFx.clamp01(progress)
                : Mth.lerp(LoadingFx.easeInOutCubic(cruisePhase), -0.06F, 1.06F);
        float clampedT = LoadingFx.clamp01(headT);
        float headX = Mth.lerp(headT, x0, x1);
        float litEndX = determinate ? Mth.lerp(clampedT, x0, x1) : headX;

        // 1. Track bed, wooden/copper ties, and base rail
        BufferBuilder track = LoadingFx.beginQuads(g, false);
        // Subtle dark rail shadow
        LoadingFx.putRect(track, m, x0 - 4, railY + 1.5F, x1 + 4, railY + 4.0F,
                LoadingFx.withAlpha(0x05060B, 0.55F * alpha));
        // Ties every 10px
        int tieDim = LoadingFx.withAlpha(LoadingFx.BRASS_DEEP, 0.42F * alpha);
        int tieLit = LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.70F * alpha);
        for (float tx = x0; tx <= x1; tx += 10.0F) {
            boolean lit = determinate ? (tx <= litEndX) : (Math.abs(tx - headX) < 56.0F);
            LoadingFx.putRect(track, m, tx - 0.8F, railY + 0.5F, tx + 0.8F, railY + 3.2F, lit ? tieLit : tieDim);
        }
        // Dark copper base rail (double line)
        LoadingFx.putRect(track, m, x0, railY - 0.5F, x1, railY + 0.5F,
                LoadingFx.withAlpha(LoadingFx.COPPER_BORDER, 0.82F * alpha));
        LoadingFx.putRect(track, m, x0, railY + 1.6F, x1, railY + 2.4F,
                LoadingFx.withAlpha(LoadingFx.BRASS_DEEP, 0.50F * alpha));

        // Illuminated traversed brass rail
        if (determinate && litEndX > x0 + 1.0F) {
            LoadingFx.putHGradient(track, m, x0, railY - 1.0F, litEndX, railY + 1.0F,
                    LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.45F * alpha),
                    LoadingFx.withAlpha(LoadingFx.BRASS_BRIGHT, 0.96F * alpha));
        } else if (!determinate) {
            float trailStart = Math.max(x0, headX - 88.0F);
            float trailEnd = Math.min(x1, headX);
            if (trailEnd > trailStart) {
                LoadingFx.putHGradient(track, m, trailStart, railY - 1.0F, trailEnd, railY + 1.0F,
                        LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.0F),
                        LoadingFx.withAlpha(LoadingFx.BRASS_BRIGHT, 0.90F * alpha));
            }
        }

        // Milestone station diamonds along the rail
        for (int i = 0; i < MILESTONE_COUNT; i++) {
            float mx = Mth.lerp(MILESTONE_POS[i], x0, x1);
            boolean lit = milestoneLit[i];
            LoadingFx.putDiamond(track, m, mx, railY + 0.5F, lit ? 4.4F : 3.2F,
                    LoadingFx.withAlpha(LoadingFx.PANEL_BG_DEEP, 0.95F * alpha));
            LoadingFx.putDiamond(track, m, mx, railY + 0.5F, lit ? 3.2F : 2.1F,
                    LoadingFx.withAlpha(lit ? LoadingFx.BRASS_BRIGHT : LoadingFx.BRASS_DEEP,
                            (lit ? 0.98F : 0.72F) * alpha));
        }
        LoadingFx.finishBatch(track);

        // 2. Additive headlight beam, milestone ripples, and chimney steam/sparks
        float trainVis = determinate ? 1.0F : (1.0F - LoadingFx.remapSmooth(Math.abs(headT - 0.5F), 0.44F, 0.56F));
        float trainAlpha = alpha * trainVis;

        BufferBuilder fx = LoadingFx.beginQuads(g, true);
        // Milestone ripples
        for (int i = 0; i < MILESTONE_COUNT; i++) {
            if (rippleAge[i] >= 0.0F) {
                float rt = LoadingFx.clamp01(rippleAge[i] / 0.90F);
                float ease = LoadingFx.easeOutCubic(rt);
                float mx = Mth.lerp(MILESTONE_POS[i], x0, x1);
                float outerR = 3.5F + ease * 19.0F;
                float thick = Mth.lerp(rt, 2.0F, 0.6F);
                int ringCol = LoadingFx.withAlpha(LoadingFx.BRASS_BRIGHT, (1.0F - rt) * 0.72F * alpha);
                LoadingFx.putRing(fx, m, mx, railY + 0.5F, Math.max(1.0F, outerR - thick), outerR, ringCol, 24);
            }
        }

        // Forward headlight cone illuminating the track ahead
        if (trainAlpha > 0.01F) {
            float lampX = headX + 3.0F;
            float lampY = railY - 5.2F;
            float beamLen = 58.0F + finishFlash * 85.0F;
            float beamEndX = Math.min(x1 + 38.0F, lampX + beamLen);
            int coneNear = LoadingFx.withAlpha(0xFFF3C8, (0.42F + finishFlash * 0.40F) * trainAlpha);
            int coneFar = LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, 0.0F);
            LoadingFx.putQuad(fx, m,
                    lampX, lampY - 1.5F, coneNear,
                    lampX, lampY + 2.0F, coneNear,
                    beamEndX, railY + 7.5F, coneFar,
                    beamEndX, railY - 19.0F, coneFar);
            // Illuminated rail strip directly under the beam
            if (beamEndX > headX) {
                LoadingFx.putHGradient(fx, m, headX, railY - 1.2F, Math.min(x1, beamEndX), railY + 1.2F,
                        LoadingFx.withAlpha(0xFFF6D6, 0.65F * trainAlpha),
                        LoadingFx.withAlpha(0xFFF6D6, 0.0F));
            }
        }

        // Chimney smoke & embers
        for (int i = 0; i < PUFF_COUNT; i++) {
            if (puffAge[i] < 0.0F) {
                continue;
            }
            float t = puffAge[i] / puffLife[i];
            float fade = (1.0F - t) * (1.0F - t) * alpha;
            if (puffEmber[i]) {
                float r = Mth.lerp(t, 1.5F, 0.5F);
                LoadingFx.putRect(fx, m, puffX[i] - r, puffY[i] - r, puffX[i] + r, puffY[i] + r,
                        LoadingFx.withAlpha(LoadingFx.EMBER_ORANGE, fade * 0.90F));
            } else {
                float r = Mth.lerp(t, 1.6F, 5.2F);
                LoadingFx.putRect(fx, m, puffX[i] - r, puffY[i] - r * 0.75F,
                        puffX[i] + r, puffY[i] + r * 0.75F,
                        LoadingFx.withAlpha(0xB8C7DC, fade * 0.22F));
            }
        }
        LoadingFx.finishBatch(fx);

        // 3. Miniature express train silhouette + warm glowing windows
        if (trainAlpha > 0.01F) {
            renderMiniatureTrain(g, m, headX, railY, x0, x1, trainAlpha, finishFlash);
        }

        // 4. Headlight radial bloom (intensifies on 100% completion surge)
        if (trainAlpha > 0.01F) {
            float glowR = 11.0F + finishFlash * 32.0F;
            LoadingFx.fillRadialGlow(g, headX + 3.0F, railY - 5.0F, glowR, glowR * 0.72F,
                    LoadingFx.withAlpha(0xFFF7DC, (0.72F + finishFlash * 0.28F) * trainAlpha),
                    LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, 0.0F), true);
        }

        // 5. Milestone station labels below the rail
        if (milestoneLabels != null && font != null) {
            int count = Math.min(MILESTONE_COUNT, milestoneLabels.length);
            for (int i = 0; i < count; i++) {
                String label = milestoneLabels[i];
                if (label == null || label.isEmpty()) {
                    continue;
                }
                float mx = Mth.lerp(MILESTONE_POS[i], x0, x1);
                boolean lit = milestoneLit[i];
                int col = LoadingFx.withAlpha(lit ? LoadingFx.BRASS_BRIGHT : SreUiStyle.MUTED,
                        (lit ? 0.92F : 0.56F) * alpha);
                LoadingFx.drawCenteredScaled(g, font, label, mx, railY + 9.5F, 0.72F, col);
            }
        }
    }

    private void renderMiniatureTrain(GuiGraphics g, Matrix4f m, float headX, float railY,
                                      float x0, float x1, float alpha, float finishFlash) {
        float bob = Mth.sin(animTime * 18.0F) * 0.45F;
        float baseY = railY - 1.5F + bob;

        BufferBuilder body = LoadingFx.beginQuads(g, false);
        int hull = LoadingFx.withAlpha(0x181513, 0.96F * alpha);
        int trim = LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.94F * alpha);
        int brightTrim = LoadingFx.withAlpha(LoadingFx.BRASS_BRIGHT, 0.98F * alpha);

        // Locomotive (streamlined Art-Deco nose facing right)
        float locoX0 = headX - 15.0F;
        float locoX1 = headX + 3.0F;
        if (locoX1 > x0 - 6.0F && locoX0 < x1 + 6.0F) {
            // Slanted nose
            LoadingFx.putQuad(body, m,
                    locoX0, baseY - 7.5F, hull,
                    locoX0, baseY, hull,
                    locoX1, baseY, hull,
                    locoX1 - 4.0F, baseY - 7.5F, hull);
            // Chimney & cab roof
            LoadingFx.putRect(body, m, headX - 6.5F, baseY - 10.2F, headX - 4.2F, baseY - 7.5F, hull);
            LoadingFx.putRect(body, m, locoX0, baseY - 8.5F, headX - 9.0F, baseY - 7.5F, trim);
            // Golden pinstripe along locomotive flank
            LoadingFx.putRect(body, m, locoX0 + 1.0F, baseY - 2.6F, locoX1 - 1.5F, baseY - 1.6F, brightTrim);
            // Headlight jewel
            LoadingFx.putRect(body, m, locoX1 - 1.5F, baseY - 5.2F, locoX1 + 0.6F, baseY - 3.2F,
                    LoadingFx.withAlpha(0xFFF9E4, alpha));
        }

        // 3 trailing carriages (clipped softly at track start x0 - 12 so they emerge naturally)
        float carW = 14.0F;
        float carGap = 2.0F;
        for (int c = 0; c < 3; c++) {
            float cx1 = locoX0 - 2.0F - c * (carW + carGap);
            float cx0 = cx1 - carW;
            if (cx1 < x0 - 8.0F || cx0 > x1 + 8.0F) {
                continue;
            }
            float visX0 = Math.max(cx0, x0 - 10.0F);
            float visX1 = Math.min(cx1, x1 + 10.0F);
            if (visX1 - visX0 < 2.0F) {
                continue;
            }
            // Coupling bar
            LoadingFx.putRect(body, m, visX1, baseY - 2.5F, Math.min(visX1 + 2.5F, x1 + 10.0F), baseY - 1.5F, trim);
            // Carriage hull + brass roof strip
            LoadingFx.putRect(body, m, visX0, baseY - 6.8F, visX1, baseY, hull);
            LoadingFx.putRect(body, m, visX0, baseY - 7.4F, visX1, baseY - 6.6F, trim);
            LoadingFx.putRect(body, m, visX0, baseY - 1.8F, visX1, baseY - 1.1F,
                    LoadingFx.withAlpha(LoadingFx.BRASS_DEEP, 0.90F * alpha));
        }
        LoadingFx.finishBatch(body);

        // Warm lit carriage windows
        BufferBuilder wins = LoadingFx.beginQuads(g, true);
        int winCol = LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, (0.90F + finishFlash * 0.10F) * alpha);
        for (int c = 0; c < 3; c++) {
            float cx1 = locoX0 - 2.0F - c * (carW + carGap);
            float cx0 = cx1 - carW;
            for (int w = 0; w < 3; w++) {
                float wx0 = cx0 + 2.0F + w * 4.0F;
                float wx1 = wx0 + 2.5F;
                if (wx0 >= x0 - 6.0F && wx1 <= x1 + 6.0F) {
                    LoadingFx.putRect(wins, m, wx0, baseY - 5.2F, wx1, baseY - 3.0F, winCol);
                }
            }
        }
        LoadingFx.finishBatch(wins);
    }
}
