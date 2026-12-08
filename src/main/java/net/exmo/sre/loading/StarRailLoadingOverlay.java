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
    private static final float SURGE_SECONDS = 0.34F;
    private static final float HANDOFF_SECONDS = 0.57F;
    private final Minecraft minecraft;
    private final ReloadInstance reload;
    private final Consumer<Optional<Throwable>> onFinish;
    private final boolean fadeIn;
    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private final LoadingFx.Spring progressSpring = new LoadingFx.Spring(0, 95, 20);
    private final BrassRailProgressRenderer rail = new BrassRailProgressRenderer();
    private final MidnightTrainScene scene = new MidnightTrainScene();

    private float progress, surgeStart;
    private float finishedAt = -1;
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
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        boolean motion = MidnightWindowRenderer.motionEnabled();
        if (finishedAt < 0 && reload.isDone() && (!motion || fadeIn || time >= 0.60F)) {
            finishedAt = time;
            surgeStart = progress;
            Optional<Throwable> failure;
            try {
                reload.checkExceptions();
                failure = Optional.empty();
            } catch (Throwable error) {
                failure = Optional.of(error);
            }
            onFinish.accept(failure);
            if (minecraft.getOverlay() != this) return;
            if (minecraft.screen != null) minecraft.screen.init(minecraft, width, height);
        }

        float finishTime = finishedAt < 0 ? 0 : time - finishedAt;
        float surge = LoadingFx.easeOutCubic(finishTime / SURGE_SECONDS);
        float reveal = finishedAt < 0 ? 0
                : motion ? LoadingFx.smoothstep((finishTime - SURGE_SECONDS) / HANDOFF_SECONDS) : 1;
        if (reveal > 0 && minecraft.screen != null) {
            minecraft.screen.renderWithTooltip(graphics, mouseX, mouseY, delta);
        }
        if (reveal >= 1) {
            minecraft.setOverlay(null);
            return;
        }

        if (finishedAt < 0) {
            float actual = Mth.clamp(reload.getActualProgress(), 0, 0.97F);
            float target = Math.max(progress, actual);
            progress = motion ? Math.max(progress, progressSpring.step(target, dt)) : target;
            progress = Math.min(progress, 0.97F);
        } else {
            progress = Mth.lerp(surge, surgeStart, 1);
        }
        float alpha = 1 - reveal;
        float density = motion ? clock.densityScale() : 0.28F;
        if (motion) scene.update(dt, 1 + surge * 1.4F);
        scene.renderStartup(graphics, width, height, alpha, density);
        renderBoarding(graphics, width, height, time, motion, alpha, surge, dt);

        if (surge > 0) {
            float wash = surge * (1 - reveal * reveal);
            LoadingFx.fillRadialGlow(graphics, width * 0.5F, height * 0.67F, width * 0.78F, height * 0.68F,
                    tint(0xFFF1BC, wash * 0.27F), tint(BRASS, 0), true);
        }
        if (fadeIn && motion && time < 0.22F) {
            graphics.fill(0, 0, width, height, tint(INK, 0.7F * (1 - LoadingFx.smoothstep(time / 0.22F))));
        }
    }

    private void renderBoarding(GuiGraphics graphics, int width, int height, float time, boolean motion,
                                float alpha, float surge, float dt) {
        int center = width / 2;
        int titleSize = Mth.clamp(height / 12, 14, 94);
        int badgeSize = Mth.clamp(height / 36, 7, 27);
        int titleY = Math.round(height * 0.211F);
        String badge = TrainLoadingPresentation.text("screen.starrailexpress.loading.badge", "NO. 001 · MIDNIGHT EXPRESS", true);
        String title = TrainLoadingPresentation.text("screen.starrailexpress.loading.title", "BOARD THE MIDNIGHT EXPRESS", true);
        TitleTypographyAssets.tracked(graphics, badge, center, titleY - badgeSize - 5, badgeSize,
                width * 4 / 5, tint(GILT, alpha), true);
        TitleTypographyAssets.tracked(graphics, title, center, titleY, titleSize, width * 4 / 5, tint(IVORY, alpha), true);
        float sweep = (time % 4.4F) / 1.15F;
        if (motion && sweep < 1) {
            TitleTypographyAssets.glint(graphics, title, center, titleY, titleSize, width * 4 / 5, sweep, alpha);
        }
        TrainLoadingPresentation.divider(graphics, center, titleY + titleSize + 8, Math.min(width / 6, 155), alpha);

        float halfRail = width * 0.33F;
        float railY = height * 0.77F;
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
