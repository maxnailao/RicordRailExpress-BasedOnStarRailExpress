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
    private static final float OPEN_SECONDS = 0.68F;
    private static final float SURGE_SECONDS = 0.22F;
    private final Minecraft minecraft;
    private final ReloadInstance reload;
    private final Consumer<Optional<Throwable>> onFinish;
    private final boolean fadeIn;
    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private float progress, travel, surgeStart;
    private float finishedAt = -1, curtainAt = -1;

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
        if (finishedAt < 0 && reload.isDone()) {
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
            if (motion) CinemaVectorAssets.prepareCurtain(minecraft.screen instanceof StarRailExpressTitleScreen);
        }

        float finishTime = finishedAt < 0 ? 0 : time - finishedAt;
        if (finishedAt < 0) {
            float actual = Mth.clamp(reload.getActualProgress(), 0, 0.99F);
            progress = Mth.lerp(motion ? Math.min(1, dt * 10) : 1, progress, Math.max(progress, actual));
        } else {
            progress = Mth.lerp(motion ? LoadingFx.easeOutCubic(finishTime / SURGE_SECONDS) : 1, surgeStart, 1);
        }
        float rate = Mth.lerp(LoadingFx.smoothstep(finishTime / SURGE_SECONDS), 1, 0.12F);
        travel += dt * rate;
        if (finishedAt < 0 || (motion && curtainAt < 0)) {
            float rumble = finishTime > 0 ? Mth.sin(finishTime * 92) * (1 - finishTime / SURGE_SECONDS) * 0.055F : 0;
            MidnightWindowRenderer.render(graphics, MidnightWindowRenderer.STORM, time, travel, rate,
                    rumble, rumble * 0.5F, 0.5F, 0.5F, 0);
            TrainLoadingPresentation.letterbox(graphics, 0);
            TrainLoadingPresentation.renderBoarding(graphics, time, progress);
            if (fadeIn && motion && time < 0.25F) {
                graphics.fill(0, 0, width, height, tint(INK, 1 - LoadingFx.smoothstep(time / 0.25F)));
            }
            if (finishedAt >= 0 && finishTime >= SURGE_SECONDS) curtainAt = time;
            return;
        }

        if (minecraft.screen != null) minecraft.screen.renderWithTooltip(graphics, mouseX, mouseY, delta);
        float opening = motion ? LoadingFx.easeOutQuart((time - curtainAt) / OPEN_SECONDS) : 1;
        if (opening < 1) {
            curtain(graphics, width, height, opening, false);
            curtain(graphics, width, height, opening, true);
            TrainLoadingPresentation.letterbox(graphics, opening);
        } else {
            minecraft.setOverlay(null);
        }
    }

    private static void curtain(GuiGraphics graphics, int width, int height, float opening, boolean right) {
        int half = (width + 1) / 2;
        int offset = Math.round(half * opening);
        int x = right ? width - half + offset : -offset;
        // Mirror texture coordinates so both quads keep Minecraft's GUI winding.
        if (!draw(graphics, Sprite.CURTAIN, x, 0, half, height, -1, right)) {
            graphics.fillGradient(x, 0, x + half, height, INK, 0xFF431320);
            int trim = right ? x : x + half - 1;
            graphics.fill(trim, 0, trim + 1, height, GILT);
        }
    }

    @Override
    public boolean isPauseScreen() { return true; }
}
