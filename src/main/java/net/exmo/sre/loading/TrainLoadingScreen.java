package net.exmo.sre.loading;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.progress.StoringChunkProgressListener;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Midnight-train & vintage-brass world generation / chunk loading screen
 * (replaces vanilla {@code LevelLoadingScreen}).
 * <p>
 * Shares {@link MidnightTrainScene#shared()} with {@link SREReceivingLevelScreen}
 * so transitioning into the chunk-receiving stage keeps sky, mountains, and snow
 * moving seamlessly without visual reset.
 */
@Environment(EnvType.CLIENT)
public class TrainLoadingScreen extends Screen {

    private static final float ENTER_SEC = 0.55F;
    private static final float END_HOLD_SEC = 0.55F;
    private static final float EXIT_SEC = 0.50F;
    private static final long SAFETY_TIMEOUT_MS = 30_000L;
    private static final long NARRATION_DELAY_MS = 2000L;
    private static final long TIP_INTERVAL_MS = 4200L;
    private static final long TIP_FADE_MS = 340L;
    private static final long ELLIPSIS_INTERVAL_MS = 460L;

    private final StoringChunkProgressListener progressListener;
    private final boolean hasProgressListener;
    private final BooleanSupplier levelReceived;
    private final long createdAt;

    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private final BrassRailProgressRenderer rail = new BrassRailProgressRenderer();
    private final LoadingFx.Spring progressSpring = new LoadingFx.Spring(0.0F, 95.0F, 18.0F);

    private boolean done;
    private float exitElapsed = -1.0F;
    private long lastNarration = -1L;

    private final List<Component> tips;
    private int tipIndex;
    private int prevTipIndex;
    private long tipChangedAt;

    private int ellipsis;
    private long lastEllipsisAt;

    public TrainLoadingScreen(StoringChunkProgressListener progressListener, BooleanSupplier levelReceived) {
        super(Component.translatable("screen.starrailexpress.loading.title"));
        this.progressListener = progressListener;
        this.hasProgressListener = progressListener != null;
        this.levelReceived = levelReceived;
        this.createdAt = Util.getMillis();
        this.tips = List.of(
                Component.translatable("loading.tip.starrailexpress.1"),
                Component.translatable("loading.tip.starrailexpress.2"),
                Component.translatable("loading.tip.starrailexpress.3"),
                Component.translatable("loading.tip.starrailexpress.4"),
                Component.translatable("loading.tip.starrailexpress.5"));
        this.tipChangedAt = this.createdAt;
    }

    @Override
    protected void init() {
        FrameAnimationRenderer.setInWorld(false);
        this.clock.reset();
        this.rail.reset();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    protected boolean shouldNarrateNavigation() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void removed() {
        this.done = true;
        this.triggerImmediateNarration(true);
    }

    @Override
    public void tick() {
        long now = Util.getMillis();

        if (exitElapsed < 0.0F
                && (this.levelReceived.getAsBoolean() || now - createdAt > SAFETY_TIMEOUT_MS)) {
            exitElapsed = 0.0F;
        }

        if (now - tipChangedAt > TIP_INTERVAL_MS) {
            prevTipIndex = tipIndex;
            tipIndex = (tipIndex + 1) % tips.size();
            tipChangedAt = now;
        }
        if (now - lastEllipsisAt > ELLIPSIS_INTERVAL_MS) {
            ellipsis = (ellipsis + 1) % 4;
            lastEllipsisAt = now;
        }
        if (now - lastNarration > NARRATION_DELAY_MS) {
            lastNarration = now;
            this.triggerImmediateNarration(true);
        }
    }

    @Override
    protected void updateNarratedWidget(NarrationElementOutput out) {
        if (done) {
            out.add(NarratedElementType.TITLE, Component.translatable("narrator.loading.done"));
        } else if (hasProgressListener) {
            out.add(NarratedElementType.TITLE, getProgressComponent());
        } else {
            out.add(NarratedElementType.TITLE, Component.translatable("loading.world.generating"));
        }
    }

    private Component getProgressComponent() {
        int percent = Mth.clamp(progressListener.getProgress(), 0, 100);
        return Component.translatable("loading.progress", percent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int w = this.width;
        int h = this.height;
        long now = Util.getMillis();
        float dt = clock.tick();

        float enterAlpha = LoadingFx.smoothstep(clock.elapsed() / ENTER_SEC);
        float exitAlpha = 1.0F;
        float resolveT = 0.0F;
        float finishFlash = 0.0F;
        float speedMult = 1.0F;
        boolean resolving = exitElapsed >= 0.0F;

        if (resolving) {
            exitElapsed += dt;
            resolveT = LoadingFx.easeOutCubic(LoadingFx.clamp01(exitElapsed / END_HOLD_SEC));
            finishFlash = Mth.sin(LoadingFx.clamp01(exitElapsed / END_HOLD_SEC) * (float) Math.PI * 0.5F);
            speedMult = 1.0F + resolveT * 1.35F;
            if (exitElapsed >= END_HOLD_SEC) {
                float fadeT = LoadingFx.clamp01((exitElapsed - END_HOLD_SEC) / EXIT_SEC);
                exitAlpha = 1.0F - LoadingFx.smoothstep(fadeT);
                finishFlash *= exitAlpha;
                if (fadeT >= 1.0F) {
                    onClose();
                    return;
                }
            }
        }
        float alpha = enterAlpha * exitAlpha;

        // 1. Shared procedural midnight train backdrop
        MidnightTrainScene scene = MidnightTrainScene.shared();
        scene.update(dt, speedMult);
        scene.renderFullLoadingScene(g, w, h, exitAlpha, clock.densityScale());

        // 2. Title & brass emblem
        int cx = w / 2;
        float titleY = h * 0.25F;
        float titleAppear = LoadingFx.easeOutCubic(LoadingFx.clamp01((clock.elapsed() - 0.06F) / 0.52F));
        float titleOffsetY = (1.0F - titleAppear) * 9.0F;
        float titleAlpha = alpha * titleAppear;

        String badge = localizedOrDefault("screen.starrailexpress.loading.badge", "NO. 001  ·  MIDNIGHT EXPRESS");
        LoadingFx.drawCenteredScaled(g, font, badge, cx, titleY - 17.0F + titleOffsetY, 0.85F,
                LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.84F * titleAlpha));

        String titleStr = this.title.getString();
        float titleScale = w < 380 ? 1.55F : 2.0F;
        LoadingFx.drawCenteredScaled(g, font, titleStr, cx, titleY + titleOffsetY, titleScale,
                LoadingFx.withAlpha(LoadingFx.BRASS_BRIGHT, titleAlpha));

        float bandW = font.width(titleStr) * titleScale + 26.0F;
        float sweep = (clock.elapsed() % 4.6F) / 1.05F;
        if (sweep < 1.0F) {
            LoadingFx.drawDiagonalSweep(g,
                    cx - bandW * 0.5F, titleY - 4.0F + titleOffsetY,
                    bandW, 24.0F, sweep, 34.0F, LoadingFx.BRASS_BRIGHT, 0.22F * titleAlpha);
        }

        LoadingFx.drawBrassDivider(g, cx, titleY + 25.0F + titleOffsetY,
                Math.min(w * 0.26F, 150.0F) * titleAppear, titleAlpha);

        // 3. Brass railway + miniature train + station milestones
        boolean determinate = hasProgressListener || resolving;
        float real = hasProgressListener ? LoadingFx.clamp01(progressListener.getProgress() / 100.0F) : 0.0F;
        float target = resolving ? Math.max(real, resolveT) : real;
        float displayProgress = LoadingFx.clamp01(progressSpring.step(target, dt));

        float halfRail = Math.min(w * 0.34F, 310.0F);
        float railX0 = cx - halfRail;
        float railX1 = cx + halfRail;
        float railY = h - Mth.clamp(h * 0.24F, 37.0F, 76.0F);

        String[] stages = getStageLabels();
        rail.update(dt, determinate, displayProgress, railX0, railX1, railY);
        rail.render(g, font, railX0, railX1, railY,
                determinate, displayProgress, alpha, finishFlash, stages);

        if (determinate) {
            String percent = String.format("%02d%%", Mth.clamp((int) (displayProgress * 100.0F + 0.5F), 0, 100));
            LoadingFx.drawScaled(g, font, percent,
                    railX1 - font.width(percent) * 0.95F, railY - 20.0F, 0.95F,
                    LoadingFx.withAlpha(LoadingFx.BRASS_BRIGHT, 0.94F * alpha), true);

            int stageIdx = Mth.clamp((int) (displayProgress * (stages.length - 0.001F)), 0, stages.length - 1);
            LoadingFx.drawScaled(g, font, stages[stageIdx],
                    railX0, railY - 19.0F, 0.85F,
                    LoadingFx.withAlpha(SreUiStyle.MUTED, 0.92F * alpha), true);
        } else {
            String status = Component.translatable("loading.world.generating").getString() + ".".repeat(ellipsis);
            LoadingFx.drawCenteredScaled(g, font, status, cx, railY - 20.0F, 0.95F,
                    LoadingFx.withAlpha(SreUiStyle.TEXT, 0.92F * alpha));
        }

        // 4. Cross-fading journey tips
        drawTips(g, cx, railY + 24.0F, alpha, now);

        // 5. Golden arrival bloom during finish hold
        if (finishFlash > 0.01F) {
            LoadingFx.fillRadialGlow(g, cx, h * 0.50F, w * 0.70F, h * 0.50F,
                    LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, 0.14F * finishFlash),
                    LoadingFx.withAlpha(LoadingFx.WINDOW_AMBER, 0.0F), true);
        }
    }

    private String[] getStageLabels() {
        return new String[]{
                localizedOrDefault("loading.stage.starrailexpress.1", "Boarding"),
                localizedOrDefault("loading.stage.starrailexpress.2", "Departure"),
                localizedOrDefault("loading.stage.starrailexpress.3", "Blizzard"),
                localizedOrDefault("loading.stage.starrailexpress.4", "Arrival")
        };
    }

    private static String localizedOrDefault(String key, String fallback) {
        return I18n.exists(key) ? I18n.get(key) : fallback;
    }

    private void drawTips(GuiGraphics g, int cx, float y, float alpha, long now) {
        float fade = LoadingFx.smoothstep((now - tipChangedAt) / (float) TIP_FADE_MS);
        if (fade < 1.0F && prevTipIndex != tipIndex) {
            drawTipLine(g, tips.get(prevTipIndex).getString(), cx, y - fade * 6.0F,
                    alpha * (1.0F - fade) * 0.84F);
        }
        drawTipLine(g, tips.get(tipIndex).getString(), cx, y + (1.0F - fade) * 6.0F,
                alpha * fade * 0.84F);
    }

    private void drawTipLine(GuiGraphics g, String text, int cx, float y, float a) {
        if (a <= 0.01F) {
            return;
        }
        LoadingFx.drawCenteredScaled(g, font, text, cx, y, 0.92F,
                LoadingFx.withAlpha(SreUiStyle.MUTED, a));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0xFF060A13);
    }
}
