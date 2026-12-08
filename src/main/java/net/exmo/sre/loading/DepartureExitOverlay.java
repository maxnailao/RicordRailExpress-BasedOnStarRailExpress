package net.exmo.sre.loading;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Overlay;

import static net.exmo.sre.loading.CinemaVectorAssets.INK;
import static net.exmo.sre.loading.TrainLoadingPresentation.tint;

/**
 * Lightweight non-pausing cinema reveal overlay that smoothly dissolves the departure
 * loading UI and retracts the letterbox bars directly into the live 3D Minecraft world.
 */
final class DepartureExitOverlay extends Overlay {
    private static final float DURATION_SECONDS = 0.48F;
    private final Minecraft minecraft;
    private final String status;
    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();

    DepartureExitOverlay(Minecraft minecraft, String status) {
        this.minecraft = minecraft;
        this.status = status;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        clock.tick();
        float t = LoadingFx.clamp01(clock.elapsed() / DURATION_SECONDS);
        if (t >= 1.0F || !MidnightWindowRenderer.motionEnabled()) {
            minecraft.setOverlay(null);
            return;
        }
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        float opening = LoadingFx.easeOutQuart(t);
        float veilAlpha = 1.0F - LoadingFx.smoothstep(t);
        float uiAlpha = 1.0F - LoadingFx.smoothstep(LoadingFx.clamp01(t / 0.72F));
        float uiScale = 1.0F - 0.055F * LoadingFx.easeOutCubic(t);
        float time = TrainLoadingPresentation.continuousSeconds();

        if (veilAlpha > 0.005F) {
            graphics.fill(0, 0, w, h, tint(INK, veilAlpha * 0.88F));
        }
        if (uiAlpha > 0.005F) {
            TrainLoadingPresentation.renderDeparture(graphics, time, -1, 0, 0, uiAlpha, uiScale, status);
        }
        TrainLoadingPresentation.letterbox(graphics, opening);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
