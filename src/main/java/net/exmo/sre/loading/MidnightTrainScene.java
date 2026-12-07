package net.exmo.sre.loading;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Procedural "Midnight Blizzard Express" backdrop & cinematic atmosphere renderer.
 * <p>
 * Two cohesive modes share one visual language:
 * <ul>
 *   <li>{@link #renderFullLoadingScene}: standalone zero-asset multi-layer parallax night scene
 *       (storm sky, moon halo, twinkling stars, dual snowy mountain ridges, speeding background
 *       express silhouette with glowing amber carriage windows, whizzing catenary poles, multi-depth
 *       diagonal snow, and warm golden embers). Shared across loading screens so transitions between
 *       world generation and receiving chunks never jump or flash.</li>
 *   <li>{@link #renderTitleAtmosphere}: cinematic foreground layer composited over the real
 *       panorama (or optional video frames) on the title screen: mouse-responsive depth snow,
 *       drifting brass motes, periodic warm carriage-window light sweeps, and film vignette.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
final class MidnightTrainScene {

    /** Shared singleton so TrainLoadingScreen -> SREReceivingLevelScreen carries continuous motion. */
    private static final MidnightTrainScene SHARED = new MidnightTrainScene();

    static MidnightTrainScene shared() {
        return SHARED;
    }

    private static final int STAR_COUNT = 54;
    private static final int SNOW_COUNT = 128;
    private static final int EMBER_COUNT = 34;

    private final float[] starX = new float[STAR_COUNT];
    private final float[] starY = new float[STAR_COUNT];
    private final float[] starPhase = new float[STAR_COUNT];
    private final float[] starSize = new float[STAR_COUNT];

    private final float[] snowX = new float[SNOW_COUNT];
    private final float[] snowY = new float[SNOW_COUNT];
    private final float[] snowDepth = new float[SNOW_COUNT];
    private final float[] snowPhase = new float[SNOW_COUNT];

    private final float[] emberX = new float[EMBER_COUNT];
    private final float[] emberY = new float[EMBER_COUNT];
    private final float[] emberSpeed = new float[EMBER_COUNT];
    private final float[] emberPhase = new float[EMBER_COUNT];
    private final float[] emberSize = new float[EMBER_COUNT];

    private float simTime = 0.0F;
    private float travelDistance = 0.0F;
    private float sweepTimer = 2.8F;
    private float sweepProgress = -1.0F;

    MidnightTrainScene() {
        int seed = 0x51A9E7;
        for (int i = 0; i < STAR_COUNT; i++) {
            seed = nextRand(seed);
            starX[i] = toUnit(seed);
            seed = nextRand(seed);
            starY[i] = toUnit(seed) * 0.50F;
            seed = nextRand(seed);
            starPhase[i] = toUnit(seed) * 6.28318F;
            seed = nextRand(seed);
            starSize[i] = 0.8F + toUnit(seed) * 1.4F;
        }
        for (int i = 0; i < SNOW_COUNT; i++) {
            seed = nextRand(seed);
            snowX[i] = toUnit(seed);
            seed = nextRand(seed);
            snowY[i] = toUnit(seed);
            seed = nextRand(seed);
            snowDepth[i] = 0.25F + toUnit(seed) * 0.75F;
            seed = nextRand(seed);
            snowPhase[i] = toUnit(seed) * 6.28318F;
        }
        for (int i = 0; i < EMBER_COUNT; i++) {
            seed = nextRand(seed);
            emberX[i] = toUnit(seed);
            seed = nextRand(seed);
            emberY[i] = 0.18F + toUnit(seed) * 0.80F;
            seed = nextRand(seed);
            emberSpeed[i] = 0.14F + toUnit(seed) * 0.28F;
            seed = nextRand(seed);
            emberPhase[i] = toUnit(seed) * 6.28318F;
            seed = nextRand(seed);
            emberSize[i] = 1.0F + toUnit(seed) * 1.8F;
        }
    }

    /** Advances particles and parallax scroll. Call once per rendered frame. */
    void update(float dt, float speedMultiplier) {
        if (dt <= 0.0F) {
            return;
        }
        simTime += dt;
        travelDistance += dt * speedMultiplier;

        for (int i = 0; i < SNOW_COUNT; i++) {
            float depth = snowDepth[i];
            float windX = (0.28F + depth * 0.56F) * (0.7F + 0.3F * speedMultiplier);
            float fallY = 0.10F + depth * 0.22F;
            snowX[i] -= windX * dt;
            snowY[i] += (fallY + Mth.sin(simTime * 2.1F + snowPhase[i]) * 0.025F) * dt;
            if (snowX[i] < -0.05F) {
                snowX[i] += 1.10F;
            }
            if (snowY[i] > 1.05F) {
                snowY[i] -= 1.10F;
            }
        }

        for (int i = 0; i < EMBER_COUNT; i++) {
            float spd = emberSpeed[i] * (0.65F + 0.35F * speedMultiplier);
            emberX[i] -= spd * dt;
            emberY[i] -= (0.045F + Mth.sin(simTime * 2.8F + emberPhase[i]) * 0.035F) * dt;
            if (emberX[i] < -0.04F) {
                emberX[i] += 1.08F;
                emberY[i] = 0.42F + ((emberPhase[i] * 0.15915F) % 1.0F) * 0.56F;
            }
            if (emberY[i] < 0.05F) {
                emberY[i] += 0.90F;
            }
        }

        // Periodic warm carriage-window light sweep across screen
        if (sweepProgress >= 0.0F) {
            sweepProgress += dt * 0.58F;
            if (sweepProgress >= 1.0F) {
                sweepProgress = -1.0F;
                sweepTimer = 4.6F + (Mth.sin(simTime * 1.37F) * 0.5F + 0.5F) * 3.2F;
            }
        } else {
            sweepTimer -= dt;
            if (sweepTimer <= 0.0F) {
                sweepProgress = 0.0F;
            }
        }
    }

    /**
     * Full procedural midnight blizzard train scene for loading overlays & screens.
     */
    void renderFullLoadingScene(GuiGraphics g, int w, int h, float alpha, float densityScale) {
        if (alpha <= 0.005F) {
            return;
        }
        Matrix4f m = g.pose().last().pose();
        float horizonY = h * 0.62F;

        // 1. Stormy midnight sky gradient + cold horizon mist
        BufferBuilder sky = LoadingFx.beginQuads(g, false);
        LoadingFx.putVGradient(sky, m, 0, 0, w, horizonY,
                LoadingFx.withAlpha(LoadingFx.NIGHT_TOP, alpha),
                LoadingFx.withAlpha(LoadingFx.NIGHT_MID, alpha));
        LoadingFx.putVGradient(sky, m, 0, horizonY, w, h,
                LoadingFx.withAlpha(LoadingFx.NIGHT_HORIZON, alpha),
                LoadingFx.withAlpha(0x090C14, alpha));
        // Subtle moonlight horizon haze band
        LoadingFx.putVGradient(sky, m, 0, horizonY - h * 0.16F, w, horizonY,
                LoadingFx.withAlpha(0x3B4D6B, 0.0F),
                LoadingFx.withAlpha(0x3B4D6B, 0.22F * alpha));
        LoadingFx.finishBatch(sky);

        // 2. Moon halo + faint distant aurora/cloud glow
        float moonX = w * 0.78F;
        float moonY = h * 0.21F;
        BufferBuilder glow = LoadingFx.beginTriangles(g, true);
        LoadingFx.putRadialGlow(glow, m, moonX, moonY, h * 0.28F, h * 0.28F,
                LoadingFx.withAlpha(0x9BB8E0, 0.14F * alpha),
                LoadingFx.withAlpha(0x9BB8E0, 0.0F), 28);
        LoadingFx.putRadialGlow(glow, m, moonX, moonY, h * 0.085F, h * 0.085F,
                LoadingFx.withAlpha(0xE8F1FF, 0.34F * alpha),
                LoadingFx.withAlpha(0x9BB8E0, 0.0F), 24);
        LoadingFx.putRadialGlow(glow, m, moonX, moonY, Math.max(9.0F, h * 0.026F), Math.max(9.0F, h * 0.026F),
                LoadingFx.withAlpha(0xFFF9E6, 0.85F * alpha),
                LoadingFx.withAlpha(0xE8F1FF, 0.0F), 20);
        // Distant warm train glow reflected onto low storm clouds
        LoadingFx.putRadialGlow(glow, m, w * 0.50F, horizonY + 8.0F, w * 0.52F, h * 0.15F,
                LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.10F * alpha),
                LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.0F), 28);
        LoadingFx.finishBatch(glow);

        // 3. Twinkling stars in upper sky
        renderStars(g, m, w, h, alpha);

        // 4. Dual parallax snowy mountain ridges
        renderMountainRidge(g, m, w, h, horizonY + 2.0F, h * 0.15F, travelDistance * 10.0F,
                0.0042F, 1.3F, LoadingFx.withAlpha(0x111A2B, 0.92F * alpha),
                LoadingFx.withAlpha(0x2A3B57, 0.32F * alpha));
        renderMountainRidge(g, m, w, h, horizonY + 12.0F, h * 0.10F, travelDistance * 26.0F,
                0.0068F, 4.1F, LoadingFx.withAlpha(0x0B111E, 0.96F * alpha),
                LoadingFx.withAlpha(0x1E2A40, 0.25F * alpha));

        // 5. Distant express viaduct & rhythmic glowing amber carriage windows along the horizon
        renderHorizonExpress(g, m, w, h, horizonY + 14.0F, alpha);

        // 6. High-speed foreground railway catenary poles & wires whipping past
        renderCatenaryPoles(g, m, w, h, horizonY + 16.0F, alpha);

        // 7. Multi-depth diagonal blizzard snow + warm brass/orange embers
        renderSnow(g, m, w, h, alpha, densityScale, 0.0F, 0.0F, 1.0F);
        renderEmbers(g, m, w, h, alpha, densityScale, 0.0F, 0.0F, 1.0F);

        // 8. Periodic warm light sweep & cinema vignette
        renderWindowSweep(g, w, h, alpha * 0.55F);
        LoadingFx.drawVignette(g, w, h, alpha);
    }

    /**
     * First-person midnight train cabin window exterior view for the reworked title screen.
     * Renders storm sky, moon halo, twinkling stars, parallax snowy mountain ranges,
     * occasional distant passing station lamp flashes, whizzing catenary poles, and heavy
     * diagonal blizzard snow — all responding smoothly to mouse parallax and rail-joint bob.
     */
    void renderCabinWindowView(GuiGraphics g, int w, int h, float alpha, float densityScale,
                               float parallaxNormX, float parallaxNormY, float horizonRatio) {
        if (alpha <= 0.005F) {
            return;
        }
        Matrix4f m = g.pose().last().pose();
        float bob = Mth.sin(simTime * 11.5F) * 0.9F + Mth.sin(simTime * 23.0F) * 0.35F;
        float horizonY = h * horizonRatio - parallaxNormY * 10.0F + bob;

        // 1. Deep stormy alpine night sky + cold blue blizzard mist near horizon
        BufferBuilder sky = LoadingFx.beginQuads(g, false);
        LoadingFx.putVGradient(sky, m, 0, 0, w, horizonY,
                LoadingFx.withAlpha(0x050914, alpha),
                LoadingFx.withAlpha(0x0F1A2E, alpha));
        LoadingFx.putVGradient(sky, m, 0, horizonY, w, h,
                LoadingFx.withAlpha(0x18253A, alpha),
                LoadingFx.withAlpha(0x070B12, alpha));
        LoadingFx.putVGradient(sky, m, 0, horizonY - h * 0.18F, w, horizonY + 8.0F,
                LoadingFx.withAlpha(0x3D5578, 0.0F),
                LoadingFx.withAlpha(0x466085, 0.24F * alpha));
        LoadingFx.finishBatch(sky);

        // 2. Moon halo + occasional distant passing station amber lamp glow
        float moonX = w * 0.72F - parallaxNormX * 8.0F;
        float moonY = Math.max(h * 0.10F, horizonY - h * 0.25F) - parallaxNormY * 4.0F;
        BufferBuilder glow = LoadingFx.beginTriangles(g, true);
        LoadingFx.putRadialGlow(glow, m, moonX, moonY, h * 0.30F, h * 0.30F,
                LoadingFx.withAlpha(0x9BC0EC, 0.16F * alpha),
                LoadingFx.withAlpha(0x9BC0EC, 0.0F), 28);
        LoadingFx.putRadialGlow(glow, m, moonX, moonY, h * 0.085F, h * 0.085F,
                LoadingFx.withAlpha(0xE8F3FF, 0.36F * alpha),
                LoadingFx.withAlpha(0x9BC0EC, 0.0F), 24);
        LoadingFx.putRadialGlow(glow, m, moonX, moonY, Math.max(8.5F, h * 0.024F), Math.max(8.5F, h * 0.024F),
                LoadingFx.withAlpha(0xFFFBE8, 0.88F * alpha),
                LoadingFx.withAlpha(0xE8F3FF, 0.0F), 20);

        // Distant passing amber station lantern flashing past every ~7.5 seconds
        float lampCycle = (simTime % 7.5F) / 1.4F;
        if (lampCycle < 1.0F) {
            float lampX = Mth.lerp(lampCycle, w * 1.12F, -w * 0.12F);
            float lampEnv = Mth.sin(lampCycle * (float) Math.PI);
            LoadingFx.putRadialGlow(glow, m, lampX, horizonY - 4.0F, w * 0.14F, h * 0.14F,
                    LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, 0.28F * lampEnv * alpha),
                    LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, 0.0F), 20);
        }
        LoadingFx.finishBatch(glow);

        // 3. Stars with subtle far-layer parallax
        renderStars(g, m, w, h, alpha * 0.92F);

        // 4. Three-tier alpine mountain & snow-pine parallax ridges rushing past the cabin window
        renderMountainRidge(g, m, w, h, horizonY + 4.0F, h * 0.17F,
                travelDistance * 14.0F + parallaxNormX * 14.0F,
                0.0040F, 1.3F, LoadingFx.withAlpha(0x111B2E, 0.94F * alpha),
                LoadingFx.withAlpha(0x364D70, 0.36F * alpha));
        renderMountainRidge(g, m, w, h, horizonY + 14.0F, h * 0.11F,
                travelDistance * 36.0F + parallaxNormX * 26.0F,
                0.0068F, 4.1F, LoadingFx.withAlpha(0x0A101D, 0.96F * alpha),
                LoadingFx.withAlpha(0x22324B, 0.26F * alpha));
        renderMountainRidge(g, m, w, h, horizonY + 28.0F, h * 0.065F,
                travelDistance * 76.0F + parallaxNormX * 42.0F,
                0.0115F, 2.7F, LoadingFx.withAlpha(0x060A12, 0.98F * alpha),
                LoadingFx.withAlpha(0x152033, 0.20F * alpha));

        // 5. High-speed trackside catenary poles & wires whipping past right outside the glass
        renderCatenaryPoles(g, m, w, h, horizonY + 12.0F, alpha * 0.88F);

        // 6. Heavy blizzard snow streaks & stray locomotive embers drifting past the glass
        renderSnow(g, m, w, h, alpha * 0.96F, densityScale, parallaxNormX, parallaxNormY, 1.12F);
        renderEmbers(g, m, w, h, alpha * 0.72F, densityScale, parallaxNormX, parallaxNormY, 0.85F);

        // 7. Periodic warm carriage-window reflection sweeping across the exterior glass
        renderWindowSweep(g, w, h, alpha * 0.62F);
    }

    /** Subtle warm floating dust motes inside the train cabin (drawn above desk & props). */
    void renderCabinDust(GuiGraphics g, int w, int h, float alpha, float densityScale,
                         float parallaxNormX, float parallaxNormY) {
        if (alpha <= 0.01F) {
            return;
        }
        Matrix4f m = g.pose().last().pose();
        renderEmbers(g, m, w, h, alpha * 0.58F, densityScale * 0.75F,
                parallaxNormX * 1.4F, parallaxNormY * 1.4F, 0.78F);
    }

    float cabinBobOffset() {
        return Mth.sin(simTime * 11.5F) * 0.65F + Mth.sin(simTime * 23.0F) * 0.25F;
    }

    /**
     * Cinematic atmosphere overlay for the title screen (layered over real panorama / video).
     */
    void renderTitleAtmosphere(GuiGraphics g, int w, int h, float alpha, float densityScale,
                               float parallaxNormX, float parallaxNormY) {
        if (alpha <= 0.005F) {
            return;
        }
        Matrix4f m = g.pose().last().pose();

        // Subtle cool-midnight / warm-brass cinematic grading wash over panorama
        BufferBuilder grade = LoadingFx.beginQuads(g, false);
        LoadingFx.putVGradient(grade, m, 0, 0, w, h,
                LoadingFx.withAlpha(0x080D18, 0.36F * alpha),
                LoadingFx.withAlpha(0x0B090C, 0.52F * alpha));
        // Gentle left-side shadow cradle for crisp menu readability without boxing the screen
        LoadingFx.putHGradient(grade, m, 0, 0, w * 0.44F, h,
                LoadingFx.withAlpha(0x070609, 0.56F * alpha),
                LoadingFx.withAlpha(0x070609, 0.0F));
        LoadingFx.finishBatch(grade);

        // Periodic warm carriage-window reflection passing across the glass
        renderWindowSweep(g, w, h, alpha * 0.72F);

        // Soft drifting snow + warm golden dust motes responding gently to cursor parallax
        renderSnow(g, m, w, h, alpha * 0.72F, densityScale, parallaxNormX, parallaxNormY, 0.78F);
        renderEmbers(g, m, w, h, alpha * 0.90F, densityScale, parallaxNormX, parallaxNormY, 0.90F);

        // Cinema vignette
        LoadingFx.drawVignette(g, w, h, alpha);
    }

    private void renderStars(GuiGraphics g, Matrix4f m, int w, int h, float alpha) {
        BufferBuilder buf = LoadingFx.beginQuads(g, true);
        for (int i = 0; i < STAR_COUNT; i++) {
            float twinkle = 0.35F + 0.65F * (0.5F + 0.5F * Mth.sin(simTime * (1.4F + (i % 5) * 0.35F) + starPhase[i]));
            float sx = starX[i] * w;
            float sy = starY[i] * h;
            float r = starSize[i] * 0.55F;
            int col = LoadingFx.withAlpha(i % 4 == 0 ? 0xFFE8BF : 0xD4E5FF, twinkle * 0.58F * alpha);
            LoadingFx.putRect(buf, m, sx - r, sy - r, sx + r, sy + r, col);
        }
        LoadingFx.finishBatch(buf);
    }

    private void renderMountainRidge(GuiGraphics g, Matrix4f m, int w, int h,
                                     float baseY, float amp, float scroll, float freq, float phase,
                                     int bodyColor, int rimColor) {
        int steps = Math.max(28, w / 22);
        float dx = (float) w / steps;
        BufferBuilder buf = LoadingFx.beginQuads(g, false);
        for (int i = 0; i < steps; i++) {
            float x0 = i * dx;
            float x1 = (i + 1) * dx;
            float y0 = baseY - ridgeHeight(x0 + scroll, freq, phase) * amp;
            float y1 = baseY - ridgeHeight(x1 + scroll, freq, phase) * amp;
            LoadingFx.putQuad(buf, m,
                    x0, y0, bodyColor,
                    x0, h, bodyColor,
                    x1, h, bodyColor,
                    x1, y1, bodyColor);
            // Faint moonlight snow rim along the ridge crest
            LoadingFx.putQuad(buf, m,
                    x0, y0, rimColor,
                    x0, y0 + 2.5F, LoadingFx.withAlpha(rimColor, 0.0F),
                    x1, y1 + 2.5F, LoadingFx.withAlpha(rimColor, 0.0F),
                    x1, y1, rimColor);
        }
        LoadingFx.finishBatch(buf);
    }

    private float ridgeHeight(float x, float freq, float phase) {
        float a = Mth.sin(x * freq + phase) * 0.50F + 0.50F;
        float b = Mth.sin(x * freq * 2.31F + phase * 1.7F) * 0.28F + 0.28F;
        float c = Mth.sin(x * freq * 4.73F - phase * 0.9F) * 0.12F + 0.12F;
        return Mth.clamp(a * 0.65F + b * 0.50F + c * 0.35F, 0.05F, 1.15F);
    }

    private void renderHorizonExpress(GuiGraphics g, Matrix4f m, int w, int h, float railY, float alpha) {
        // Gentle rail-joint bobbing
        float bob = Mth.sin(simTime * 13.5F) * 0.55F + Mth.sin(simTime * 27.0F) * 0.22F;
        float deckY = railY + bob * 0.25F;

        // Viaduct bed & sweeping arch pillars
        BufferBuilder struct = LoadingFx.beginQuads(g, false);
        int bridgeDark = LoadingFx.withAlpha(0x070A12, 0.95F * alpha);
        LoadingFx.putRect(struct, m, 0, deckY, w, deckY + 6.0F, bridgeDark);
        // Subtle brass glinting top rail edge
        LoadingFx.putRect(struct, m, 0, deckY - 1.0F, w, deckY, LoadingFx.withAlpha(LoadingFx.BRASS_DEEP, 0.45F * alpha));

        float pillarSpacing = 96.0F;
        float pillarScroll = (travelDistance * 92.0F) % pillarSpacing;
        for (float px = -pillarScroll; px < w + pillarSpacing; px += pillarSpacing) {
            LoadingFx.putRect(struct, m, px, deckY + 5.0F, px + 11.0F, h, bridgeDark);
            // Arch brace shoulders
            LoadingFx.putQuad(struct, m,
                    px - 10.0F, deckY + 5.0F, bridgeDark,
                    px, deckY + 18.0F, bridgeDark,
                    px + 11.0F, deckY + 18.0F, bridgeDark,
                    px + 21.0F, deckY + 5.0F, bridgeDark);
        }

        // Distant speeding carriages silhouette (subtle rhythmic train profile)
        float carH = Math.max(11.0F, h * 0.036F);
        float carTop = deckY - carH - 1.5F + bob;
        float carPitch = 78.0F;
        float carOffset = (travelDistance * 36.0F) % carPitch;
        int carBody = LoadingFx.withAlpha(0x0C101A, 0.92F * alpha);
        int roofRim = LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.34F * alpha);
        for (float cx = -carPitch + carOffset; cx < w + carPitch; cx += carPitch) {
            float x0 = cx + 2.0F;
            float x1 = cx + carPitch - 3.0F;
            LoadingFx.putRect(struct, m, x0, carTop, x1, deckY - 1.0F + bob, carBody);
            LoadingFx.putRect(struct, m, x0 + 2.0F, carTop, x1 - 2.0F, carTop + 1.0F, roofRim);
        }
        LoadingFx.finishBatch(struct);

        // Glowing amber carriage windows + downward light cones spilling into the snowstorm
        BufferBuilder lights = LoadingFx.beginQuads(g, true);
        int winBright = LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, 0.72F * alpha);
        int winBeamTop = LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, 0.16F * alpha);
        int winBeamBot = LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, 0.0F);
        float winY = carTop + carH * 0.28F;
        float winH = Math.max(3.0F, carH * 0.36F);
        for (float cx = -carPitch + carOffset; cx < w + carPitch; cx += carPitch) {
            for (int wIdx = 0; wIdx < 4; wIdx++) {
                float wx0 = cx + 9.0F + wIdx * 15.5F;
                float wx1 = wx0 + 8.5F;
                LoadingFx.putRect(lights, m, wx0, winY, wx1, winY + winH, winBright);
                // Slanted light beam spilling downward-left through drifting snow
                LoadingFx.putQuad(lights, m,
                        wx0, winY + winH, winBeamTop,
                        wx0 - 16.0F, deckY + 26.0F, winBeamBot,
                        wx1 - 4.0F, deckY + 26.0F, winBeamBot,
                        wx1, winY + winH, winBeamTop);
            }
        }
        LoadingFx.finishBatch(lights);
    }

    private void renderCatenaryPoles(GuiGraphics g, Matrix4f m, int w, int h, float baseY, float alpha) {
        float spacing = Math.max(210.0F, w * 0.30F);
        float scroll = (travelDistance * 290.0F) % spacing;
        BufferBuilder buf = LoadingFx.beginQuads(g, false);
        int poleColor = LoadingFx.withAlpha(0x05070C, 0.76F * alpha);
        int wireColor = LoadingFx.withAlpha(0x1E2B40, 0.42F * alpha);

        // Overhead sagging catenary wire hint
        float wireY = baseY - h * 0.24F;
        LoadingFx.putRect(buf, m, 0, wireY, w, wireY + 1.0F, wireColor);

        for (float px = w + spacing - scroll; px > -spacing; px -= spacing) {
            // Vertical pole + cantilevered arm
            LoadingFx.putRect(buf, m, px, wireY - 10.0F, px + 3.0F, h, poleColor);
            LoadingFx.putRect(buf, m, px - 14.0F, wireY, px + 3.0F, wireY + 2.0F, poleColor);
            LoadingFx.putStrokeSegment(buf, m, px - 12.0F, wireY + 1.0F, px + 1.5F, wireY - 9.0F, 1.4F, poleColor);
        }
        LoadingFx.finishBatch(buf);
    }

    private void renderSnow(GuiGraphics g, Matrix4f m, int w, int h,
                            float alpha, float densityScale,
                            float px, float py, float streakScale) {
        int count = Math.max(24, (int) (SNOW_COUNT * densityScale));
        BufferBuilder buf = LoadingFx.beginQuads(g, true);
        for (int i = 0; i < count; i++) {
            float depth = snowDepth[i];
            float x = snowX[i] * w - px * depth * 18.0F;
            float y = snowY[i] * h - py * depth * 12.0F;
            float len = (2.2F + depth * 6.5F) * streakScale;
            float thick = 0.7F + depth * 0.9F;
            float a = (0.14F + depth * 0.34F) * alpha;
            int head = LoadingFx.withAlpha(0xDCEBFF, a);
            int tail = LoadingFx.withAlpha(0xDCEBFF, 0.0F);
            // Slanted wind-blown snow streak
            float dx = len * 1.45F;
            float dy = -len * 0.52F;
            LoadingFx.putQuad(buf, m,
                    x, y, head,
                    x, y + thick, head,
                    x + dx, y + dy + thick, tail,
                    x + dx, y + dy, tail);
        }
        LoadingFx.finishBatch(buf);
    }

    private void renderEmbers(GuiGraphics g, Matrix4f m, int w, int h,
                              float alpha, float densityScale,
                              float px, float py, float glowScale) {
        int count = Math.max(10, (int) (EMBER_COUNT * densityScale));
        BufferBuilder buf = LoadingFx.beginQuads(g, true);
        for (int i = 0; i < count; i++) {
            float pulse = 0.55F + 0.45F * Mth.sin(simTime * 3.4F + emberPhase[i]);
            float x = emberX[i] * w - px * 10.0F;
            float y = emberY[i] * h - py * 8.0F;
            float r = emberSize[i] * glowScale;
            int coreColor = (i % 3 == 0) ? LoadingFx.EMBER_ORANGE : LoadingFx.BRASS_BRIGHT;
            int core = LoadingFx.withAlpha(coreColor, 0.62F * pulse * alpha);
            int halo = LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.22F * pulse * alpha);
            LoadingFx.putRect(buf, m, x - r * 1.6F, y - r * 1.6F, x + r * 1.6F, y + r * 1.6F, halo);
            LoadingFx.putRect(buf, m, x - r * 0.6F, y - r * 0.6F, x + r * 0.6F, y + r * 0.6F, core);
        }
        LoadingFx.finishBatch(buf);
    }

    private void renderWindowSweep(GuiGraphics g, int w, int h, float alpha) {
        if (sweepProgress < 0.0F || alpha <= 0.01F) {
            return;
        }
        float env = Mth.sin(sweepProgress * (float) Math.PI);
        LoadingFx.drawDiagonalSweep(g, 0, 0, w, h, sweepProgress,
                Math.max(90.0F, w * 0.16F), LoadingFx.WINDOW_AMBER, 0.085F * env * alpha);
    }

    private static int nextRand(int s) {
        s ^= (s << 13);
        s ^= (s >>> 17);
        s ^= (s << 5);
        return s;
    }

    private static float toUnit(int s) {
        return (s & 0x7FFFFFFF) / (float) 0x7FFFFFFF;
    }
}
