package net.exmo.sre.loading;

import io.wifi.starrailexpress.SRE;
import net.exmo.sre.loading.texture.ConfigTexture;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Midnight-train & vintage-brass resource loading overlay (replaces vanilla Mojang splash).
 * <p>
 * Renders the zero-asset procedural midnight blizzard express scene, an illuminated brass
 * railway with a miniature locomotive and station milestones, and a seamless surge-and-fade
 * handoff directly into the live title screen cover once resource reload finishes.
 */
@Environment(EnvType.CLIENT)
public class StarRailLoadingOverlay extends Overlay {

    private static final float ENTER_SEC = 0.55F;
    private static final float SURGE_SEC = 0.32F;
    private static final float EXIT_FADE_SEC = 0.58F;
    private static final long TIP_INTERVAL_MS = 4000L;
    private static final long TIP_FADE_MS = 360L;

    /** Preserved for external callers (LoadingScreenMixin). */
    private static final ResourceLocation BG_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "background.png");

    // ASCII-safe strings for earliest startup before font/language packs finish loading.
    private static final String BADGE = "NO. 001  ·  MIDNIGHT EXPRESS";
    private static final String TITLE = "RICORD RAIL EXPRESS";
    private static final String[] MILESTONES = {
            "BOARDING", "DEPARTURE", "BLIZZARD", "ARRIVAL"
    };
    private static final List<String> TIPS = List.of(
            "Calibrating brass compass & rail signal",
            "Stoking the locomotive boiler for departure",
            "Inspecting passenger tickets across all carriages",
            "Snowstorm ahead — keeping all carriage lamps lit",
            "Approaching the midnight terminal"
    );

    private final Minecraft minecraft;
    private final ReloadInstance reload;
    private final Consumer<Optional<Throwable>> onFinish;
    private final boolean fadeIn;

    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private final BrassRailProgressRenderer rail = new BrassRailProgressRenderer();
    private final LoadingFx.Spring progressSpring = new LoadingFx.Spring(0.0F, 95.0F, 18.0F);

    private boolean finishHandled = false;
    private float exitElapsed = 0.0F;
    private float enterElapsed = 0.0F;

    private int tipIndex = 0;
    private int prevTipIndex = 0;
    private long tipChangedAt;

    public StarRailLoadingOverlay(Minecraft mc, ReloadInstance reloader,
                                  Consumer<Optional<Throwable>> errorConsumer, boolean fadeIn) {
        this.minecraft = mc;
        this.reload = reloader;
        this.onFinish = errorConsumer;
        this.fadeIn = fadeIn;
        this.tipChangedAt = Util.getMillis();

        FrameAnimationRenderer.setInWorld(false);
        this.clock.reset();
        this.rail.reset();
    }

    public static void registerTextures(Minecraft minecraft) {
        minecraft.getTextureManager().register(BG_TEXTURE, new ConfigTexture(BG_TEXTURE));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int w = g.guiWidth();
        int h = g.guiHeight();
        long now = Util.getMillis();
        float dt = clock.tick();
        enterElapsed += dt;

        // Trigger reload completion callback once, then play a smooth surge + fade handoff
        // so the newly initialized title screen cover emerges seamlessly underneath.
        if (!finishHandled && reload.isDone()) {
            finishHandled = true;
            Optional<Throwable> failure;
            try {
                reload.checkExceptions();
                failure = Optional.empty();
            } catch (Throwable error) {
                failure = Optional.of(error);
            }
            onFinish.accept(failure);
            if (minecraft.getOverlay() != this) {
                return;
            }
            if (minecraft.screen != null) {
                minecraft.screen.init(minecraft, w, h);
            }
        }

        float finishFlash = 0.0F;
        float exitAlpha = 1.0F;
        float speedMult = 1.0F;
        if (finishHandled) {
            exitElapsed += dt;
            float surgeT = LoadingFx.clamp01(exitElapsed / SURGE_SEC);
            finishFlash = Mth.sin(surgeT * (float) Math.PI * 0.5F);
            speedMult = 1.0F + surgeT * 1.4F;
            if (exitElapsed > SURGE_SEC) {
                float fadeT = LoadingFx.clamp01((exitElapsed - SURGE_SEC) / EXIT_FADE_SEC);
                exitAlpha = 1.0F - LoadingFx.smoothstep(fadeT);
                finishFlash *= exitAlpha;
            }
        }

        float enterAlpha = fadeIn ? LoadingFx.smoothstep(enterElapsed / ENTER_SEC) : 1.0F;
        float alpha = enterAlpha * exitAlpha;

        // 1. Procedural midnight blizzard train scene
        MidnightTrainScene scene = MidnightTrainScene.shared();
        scene.update(dt, speedMult);
        if (alpha < 1.0F && minecraft.screen != null) {
            minecraft.screen.render(g, mouseX, mouseY, partialTick);
        }
        if (exitAlpha <= 0.0F) {
            if (minecraft.getOverlay() == this) {
                minecraft.setOverlay(null);
            }
            return;
        }
        scene.renderFullLoadingScene(g, w, h, alpha, clock.densityScale());

        // 2. Smooth spring-driven progress
        float rawTarget = finishHandled ? 1.0F : LoadingFx.clamp01(reload.getActualProgress());
        float displayProgress = LoadingFx.clamp01(progressSpring.step(rawTarget, dt));
        if (finishHandled) {
            displayProgress = Math.max(displayProgress, LoadingFx.easeOutCubic(exitElapsed / SURGE_SEC));
        }

        // 3. Header emblem & brass title with subtle periodic metallic sweep
        int cx = w / 2;
        float titleY = h * 0.25F;
        float titleAppear = LoadingFx.easeOutCubic(LoadingFx.clamp01((enterElapsed - 0.08F) / 0.55F));
        float titleOffsetY = (1.0F - titleAppear) * 10.0F;
        float titleAlpha = alpha * titleAppear;

        LoadingFx.drawCenteredScaled(g, minecraft.font, BADGE, cx, titleY - 18.0F + titleOffsetY, 0.85F,
                LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.85F * titleAlpha));

        float titleScale = w < 380 ? 1.55F : 2.10F;
        LoadingFx.drawCenteredScaled(g, minecraft.font, TITLE, cx, titleY + titleOffsetY, titleScale,
                LoadingFx.withAlpha(LoadingFx.BRASS_BRIGHT, titleAlpha));

        // Metallic glint sweeping gently over the title band
        float titleBandW = minecraft.font.width(TITLE) * titleScale + 24.0F;
        float sweepPhase = (clock.elapsed() % 4.4F) / 1.1F;
        if (sweepPhase < 1.0F) {
            LoadingFx.drawDiagonalSweep(g,
                    cx - titleBandW * 0.5F, titleY - 4.0F + titleOffsetY,
                    titleBandW, 24.0F,
                    sweepPhase, 36.0F, LoadingFx.BRASS_BRIGHT, 0.22F * titleAlpha);
        }

        float ruleHalfW = Math.min(w * 0.28F, 155.0F) * titleAppear;
        LoadingFx.drawBrassDivider(g, cx, titleY + 25.0F + titleOffsetY, ruleHalfW, titleAlpha);

        // 4. Brass railway + illuminated miniature train + milestone stations
        float halfRail = Math.min(w * 0.34F, 310.0F);
        float railX0 = cx - halfRail;
        float railX1 = cx + halfRail;
        float railY = h - Mth.clamp(h * 0.24F, 37.0F, 76.0F);

        rail.update(dt, true, displayProgress, railX0, railX1, railY);
        rail.render(g, minecraft.font, railX0, railX1, railY,
                true, displayProgress, alpha, finishFlash, MILESTONES);

        // Percent readout nestled above the right end of the rail
        String percent = String.format("%02d%%", Mth.clamp((int) (displayProgress * 100.0F + 0.5F), 0, 100));
        LoadingFx.drawScaled(g, minecraft.font, percent,
                railX1 - minecraft.font.width(percent) * 0.95F, railY - 20.0F, 0.95F,
                LoadingFx.withAlpha(LoadingFx.BRASS_BRIGHT, 0.92F * alpha), true);

        // Current stage short label above the left end of the rail
        int stageIdx = Mth.clamp((int) (displayProgress * (MILESTONES.length - 0.001F)), 0, MILESTONES.length - 1);
        LoadingFx.drawScaled(g, minecraft.font, MILESTONES[stageIdx],
                railX0, railY - 19.0F, 0.85F,
                LoadingFx.withAlpha(SreUiStyle.MUTED, 0.90F * alpha), true);

        // 5. Cross-fading flavor tips below milestones
        drawTip(g, cx, (int) (railY + 24.0F), alpha, now);

        // 6. Subtle warm golden curtain wash during the finish handoff
        if (finishFlash > 0.01F) {
            LoadingFx.fillRadialGlow(g, cx, h * 0.50F, w * 0.72F, h * 0.52F,
                    LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, 0.16F * finishFlash),
                    LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, 0.0F), true);
        }
    }

    private void drawTip(GuiGraphics g, int cx, int y, float alpha, long now) {
        if (now - tipChangedAt > TIP_INTERVAL_MS) {
            prevTipIndex = tipIndex;
            tipIndex = (tipIndex + 1) % TIPS.size();
            tipChangedAt = now;
        }

        float fade = LoadingFx.smoothstep((now - tipChangedAt) / (float) TIP_FADE_MS);
        if (fade < 1.0F && prevTipIndex != tipIndex) {
            drawTipLine(g, TIPS.get(prevTipIndex), cx, y - fade * 6.0F, alpha * (1.0F - fade) * 0.82F);
        }
        drawTipLine(g, TIPS.get(tipIndex), cx, y + (1.0F - fade) * 6.0F, alpha * fade * 0.82F);
    }

    private void drawTipLine(GuiGraphics g, String text, int cx, float y, float a) {
        if (a <= 0.01F) {
            return;
        }
        LoadingFx.drawCenteredScaled(g, minecraft.font, text, cx, y, 0.92F,
                LoadingFx.withAlpha(SreUiStyle.MUTED, a));
    }

    @Override
    public boolean isPauseScreen() {
        return !finishHandled;
    }

    /** Factory preserved for Mod loaders / Mixins. */
    public static StarRailLoadingOverlay newInstance(Minecraft mc, ReloadInstance ri,
                                                     Consumer<Optional<Throwable>> handler, boolean fadeIn) {
        return new StarRailLoadingOverlay(mc, ri, handler, fadeIn);
    }
}
