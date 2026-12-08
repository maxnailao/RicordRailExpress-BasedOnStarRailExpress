package net.exmo.sre.loading;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.Arrays;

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

    BrassRailProgressRenderer() {
        reset();
    }

    void reset() {
        animTime = 0.0F;
        puffSpawnAccum = 0.0F;
        for (int i = 0; i < MILESTONE_COUNT; i++) {
            rippleAge[i] = -1.0F;
            milestoneLit[i] = false;
        }
        clearPuffs();
    }

    void clearPuffs() {
        Arrays.fill(puffAge, -1);
    }

    void update(float dt, float progress, float headX, float railY, boolean motion) {
        if (motion) animTime += dt;
        for (int i = 0; i < MILESTONE_COUNT; i++) {
            if (progress >= MILESTONE_POS[i] && !milestoneLit[i]) {
                milestoneLit[i] = true;
                if (motion) rippleAge[i] = 0;
            }
        }
        if (!motion) return;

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
        float chimneyX = headX - 5.0F;
        float chimneyY = railY - 10.5F;
        puffSpawnAccum += dt * 26.0F;
        while (puffSpawnAccum >= 1.0F) {
            puffSpawnAccum -= 1.0F;
            spawnPuff(chimneyX, chimneyY);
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

    void render(GuiGraphics g, float x0, float x1, float railY, float progress,
                float alpha, float finishFlash) {
        if (alpha <= 0.01F) return;
        Matrix4f m = g.pose().last().pose();
        float headX = Mth.lerp(progress, x0, x1);
        float litEndX = headX;

        // 1. Track bed, wooden/copper ties, and base rail
        BufferBuilder track = LoadingFx.beginQuads(g);
        // Subtle dark rail shadow
        LoadingFx.putRect(track, m, x0 - 4, railY + 1.5F, x1 + 4, railY + 4.0F,
                LoadingFx.withAlpha(0x05060B, 0.55F * alpha));
        // Ties every 10px
        int tieDim = LoadingFx.withAlpha(LoadingFx.BRASS_DEEP, 0.42F * alpha);
        int tieLit = LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.70F * alpha);
        for (float tx = x0; tx <= x1; tx += 10.0F) {
            boolean lit = tx <= litEndX;
            LoadingFx.putRect(track, m, tx - 0.8F, railY + 0.5F, tx + 0.8F, railY + 3.2F, lit ? tieLit : tieDim);
        }
        // Dark copper base rail (double line)
        LoadingFx.putRect(track, m, x0, railY - 0.5F, x1, railY + 0.5F,
                LoadingFx.withAlpha(LoadingFx.COPPER_BORDER, 0.82F * alpha));
        LoadingFx.putRect(track, m, x0, railY + 1.6F, x1, railY + 2.4F,
                LoadingFx.withAlpha(LoadingFx.BRASS_DEEP, 0.50F * alpha));

        // Illuminated traversed brass rail
        if (litEndX > x0 + 1.0F) {
            LoadingFx.putHGradient(track, m, x0, railY - 1.0F, litEndX, railY + 1.0F,
                    LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.45F * alpha),
                    LoadingFx.withAlpha(LoadingFx.BRASS_BRIGHT, 0.96F * alpha));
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
        LoadingFx.finishBatch(track, false);

        // 2. Additive headlight beam, milestone ripples, and chimney steam/sparks
        float trainAlpha = alpha;

        BufferBuilder fx = LoadingFx.beginQuads(g);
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
            float beamEndX = lampX + beamLen;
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
            }
        }
        LoadingFx.finishBatch(fx, true);
        renderSteam(g, m, alpha);

        // 3. Miniature express train silhouette + warm glowing windows
        if (trainAlpha > 0.01F) {
            renderMiniatureTrain(g, m, headX, railY, trainAlpha, finishFlash);
        }

        // 4. Headlight radial bloom (intensifies on 100% completion surge)
        if (trainAlpha > 0.01F) {
            float glowR = 11.0F + finishFlash * 32.0F;
            LoadingFx.fillRadialGlow(g, headX + 3.0F, railY - 5.0F, glowR, glowR * 0.72F,
                    LoadingFx.withAlpha(0xFFF7DC, (0.72F + finishFlash * 0.28F) * trainAlpha),
                    LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, 0.0F), true);
        }

    }

    private void renderSteam(GuiGraphics graphics, Matrix4f matrix, float opacity) {
        BufferBuilder steam = LoadingFx.beginTriangles(graphics);
        for (int i = 0; i < PUFF_COUNT; i++) {
            if (puffAge[i] < 0 || puffEmber[i]) continue;
            float age = puffAge[i] / puffLife[i];
            float size = Mth.lerp(age, 2.3F, 7.2F);
            LoadingFx.putRadialGlow(steam, matrix, puffX[i], puffY[i], size, size * 0.68F,
                    LoadingFx.withAlpha(0xB8C7DC, (1 - age) * (1 - age) * opacity * 0.32F), 0, 14);
        }
        LoadingFx.finishBatch(steam, false);
    }

    void renderLabels(GuiGraphics g, float x0, float x1, float top, float alpha, int labelSize) {
        for (int i = 0; i < MILESTONE_COUNT; i++) {
            int x = Math.round(Mth.lerp(MILESTONE_POS[i], x0, x1));
            String label = TrainLoadingPresentation.stage(i);
            TitleTypographyAssets.draw(g, label, x, Math.round(top), labelSize,
                    (int) ((x1 - x0) / 3) - 4, LoadingFx.withAlpha(
                            milestoneLit[i] ? LoadingFx.BRASS_BRIGHT : 0xC6A888, alpha), true, false);
        }
    }

    private void renderMiniatureTrain(GuiGraphics g, Matrix4f m, float headX, float railY,
                                      float alpha, float finishFlash) {
        float bob = Mth.sin(animTime * 18.0F) * 0.45F;
        float baseY = railY - 1.5F + bob;

        BufferBuilder body = LoadingFx.beginQuads(g);
        int hull = LoadingFx.withAlpha(0x181513, 0.96F * alpha);
        int trim = LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.94F * alpha);
        int brightTrim = LoadingFx.withAlpha(LoadingFx.BRASS_BRIGHT, 0.98F * alpha);

        // Locomotive (streamlined Art-Deco nose facing right)
        float locoX0 = headX - 15.0F;
        float locoX1 = headX + 3.0F;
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

        // The full consist is visible as it leaves the first station.
        float carW = 14.0F;
        float carGap = 2.0F;
        for (int c = 0; c < 3; c++) {
            float cx1 = locoX0 - 2.0F - c * (carW + carGap);
            float cx0 = cx1 - carW;
            // Coupling bar
            LoadingFx.putRect(body, m, cx1, baseY - 2.5F, cx1 + 2.5F, baseY - 1.5F, trim);
            // Carriage hull + brass roof strip
            LoadingFx.putRect(body, m, cx0, baseY - 6.8F, cx1, baseY, hull);
            LoadingFx.putRect(body, m, cx0, baseY - 7.4F, cx1, baseY - 6.6F, trim);
            LoadingFx.putRect(body, m, cx0, baseY - 1.8F, cx1, baseY - 1.1F,
                    LoadingFx.withAlpha(LoadingFx.BRASS_DEEP, 0.90F * alpha));
        }
        LoadingFx.finishBatch(body, false);

        // Warm lit carriage windows
        BufferBuilder wins = LoadingFx.beginQuads(g);
        int winCol = LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, (0.90F + finishFlash * 0.10F) * alpha);
        for (int c = 0; c < 3; c++) {
            float cx1 = locoX0 - 2.0F - c * (carW + carGap);
            float cx0 = cx1 - carW;
            for (int w = 0; w < 3; w++) {
                float wx0 = cx0 + 2.0F + w * 4.0F;
                float wx1 = wx0 + 2.5F;
                LoadingFx.putRect(wins, m, wx0, baseY - 5.2F, wx1, baseY - 3.0F, winCol);
            }
        }
        LoadingFx.finishBatch(wins, true);
    }
}
