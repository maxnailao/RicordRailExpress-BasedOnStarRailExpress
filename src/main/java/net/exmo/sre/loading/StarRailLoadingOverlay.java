package net.exmo.sre.loading;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.util.Mth;

import java.util.Optional;
import java.util.function.Consumer;

import static net.exmo.sre.loading.CinemaVectorAssets.*;
import static net.exmo.sre.loading.TrainLoadingPresentation.tint;

public class StarRailLoadingOverlay extends Overlay {
    private static final float MIN_SHOW_SECONDS = 0.85F;
    private static final float MAX_LOADING_RATE = 1.12F;
    private static final float MAX_FINISH_RATE = 1.42F;
    private static final float OUTRO_SECONDS = 0.34F;
    private static final float HANDOFF_SECONDS = 0.52F;

    private final Minecraft minecraft;
    private final ReloadInstance reload;
    private final Consumer<Optional<Throwable>> onFinish;
    private final boolean fadeIn;
    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private final LoadingFx.Spring progressSpring = new LoadingFx.Spring(0, 72, 17);
    private final BrassRailProgressRenderer rail = new BrassRailProgressRenderer();
    private final MidnightTrainScene scene = MidnightTrainScene.shared();

    private float progress;
    private float finishedAt = -1;
    private boolean reloadFinalized;
    private int framesRendered;
    private int previousWidth, previousHeight;

    public StarRailLoadingOverlay(Minecraft minecraft, ReloadInstance reload,
                                  Consumer<Optional<Throwable>> onFinish, boolean fadeIn) {
        this.minecraft = minecraft;
        this.reload = reload;
        this.onFinish = onFinish;
        this.fadeIn = fadeIn;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        float dt = clock.tick(), time = clock.elapsed();
        framesRendered++;
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        boolean motion = MidnightWindowRenderer.motionEnabled();

        // Pre-warm one Skija carriage/dial texture per frame after the splash is visible so handoff never hitches.
        if (framesRendered > 2 && finishedAt < 0) {
            CinemaVectorAssets.warmNextSprite();
        }

        boolean reloadDone = reload.isDone();
        if (finishedAt < 0) {
            float rawTarget = reloadDone ? 1.0F : Mth.clamp(reload.getActualProgress(), 0, 0.95F);
            if (!motion) {
                progress = rawTarget;
            } else {
                float sprung = progressSpring.step(Math.max(progress, rawTarget), dt);
                float maxStep = dt * (reloadDone ? MAX_FINISH_RATE : MAX_LOADING_RATE);
                progress = Mth.clamp(Math.min(sprung, progress + maxStep), progress, rawTarget);
            }
            if (reloadDone && (!motion || (progress >= 0.992F && time >= MIN_SHOW_SECONDS))) {
                progress = 1.0F;
                finishedAt = time;
                finalizeReload(width, height);
                if (minecraft.getOverlay() != this) return;
            }
        }

        float finishTime = finishedAt < 0 ? 0 : time - finishedAt;
        float surge = finishedAt < 0 ? 0 : LoadingFx.easeOutCubic(finishTime / OUTRO_SECONDS);
        float uiFade = finishedAt < 0 ? 1
                : motion ? 1 - LoadingFx.smoothstep(finishTime / (OUTRO_SECONDS * 0.85F)) : 0;
        float reveal = finishedAt < 0 ? 0
                : motion ? LoadingFx.smoothstep((finishTime - OUTRO_SECONDS) / HANDOFF_SECONDS) : 1;

        if (reveal > 0 && minecraft.screen != null) {
            minecraft.screen.renderWithTooltip(graphics, mouseX, mouseY, delta);
        }
        if (reveal >= 1) {
            minecraft.setOverlay(null);
            return;
        }

        float backdropAlpha = 1 - reveal;
        float density = motion ? clock.densityScale() : 0.28F;
        if (motion) scene.update(dt, 1 + surge * 1.15F);
        scene.renderStartup(graphics, width, height, backdropAlpha, density);

        if (uiFade > 0.005F) {
            float drift = (1 - uiFade) * -6.0F;
            renderBoarding(graphics, width, height, time, motion, uiFade * backdropAlpha, surge, dt, drift);
        }

        if (surge > 0) {
            float wash = surge * (1 - reveal * reveal);
            LoadingFx.fillRadialGlow(graphics, width * 0.5F, height * 0.62F, width * 0.82F, height * 0.72F,
                    tint(0xFFF1BC, wash * 0.24F), tint(BRASS, 0), true);
        }
        if (fadeIn && motion && time < 0.28F) {
            graphics.fill(0, 0, width, height, tint(INK, 0.78F * (1 - LoadingFx.smoothstep(time / 0.28F))));
        }
    }

    private void finalizeReload(int width, int height) {
        if (reloadFinalized) return;
        reloadFinalized = true;
        Optional<Throwable> failure;
        try {
            reload.checkExceptions();
            failure = Optional.empty();
        } catch (Throwable error) {
            failure = Optional.of(error);
        }
        onFinish.accept(failure);
        if (minecraft.getOverlay() == this && minecraft.screen != null) {
            minecraft.screen.init(minecraft, width, height);
        }
    }

    private void renderBoarding(GuiGraphics graphics, int width, int height, float time, boolean motion,
                                float alpha, float surge, float dt, float driftY) {
        int center = width / 2;
        int titleSize = Mth.clamp(height / 12, 14, 94);
        int badgeSize = Mth.clamp(height / 36, 7, 27);
        int titleY = Math.round(height * 0.225F + driftY);
        String title = TrainLoadingPresentation.text("screen.starrailexpress.loading.title", "ALL ABOARD THE TRAIN", true);
        TitleTypographyAssets.tracked(graphics, title, center, titleY, titleSize, width * 4 / 5, tint(IVORY, alpha), true);
        float sweep = (time % 4.4F) / 1.15F;
        if (motion && sweep < 1) {
            TitleTypographyAssets.glint(graphics, title, center, titleY, titleSize, width * 4 / 5, sweep, alpha);
        }
        TrainLoadingPresentation.divider(graphics, center, titleY + titleSize + 9, Math.min(width / 6, 155), alpha);

        float halfRail = width * 0.33F;
        float railY = height * 0.77F - driftY * 0.6F;
        float scale = Mth.clamp(height / 275F, 1.02F, 2.8F);
        float x0 = -halfRail / scale, x1 = halfRail / scale;
        if (width != previousWidth || height != previousHeight) {
            rail.clearPuffs();
            previousWidth = width;
            previousHeight = height;
        }
        rail.update(dt, progress, Mth.lerp(progress, x0, x1), 0, motion);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(center, railY, 0);
        pose.scale(scale, scale, 1);
        rail.render(graphics, x0, x1, 0, progress, alpha, surge);
        pose.popPose();
        rail.renderLabels(graphics, center - halfRail, center + halfRail, railY + 8 * scale, alpha, badgeSize);
        TitleTypographyAssets.percentage(graphics, Math.round(progress * 100), center,
                Math.round(railY - 38 * scale), badgeSize + 2, tint(GILT, alpha));
        TrainLoadingPresentation.startupTips(graphics, time, alpha);
    }

    @Override
    public boolean isPauseScreen() { return finishedAt < 0; }
}
