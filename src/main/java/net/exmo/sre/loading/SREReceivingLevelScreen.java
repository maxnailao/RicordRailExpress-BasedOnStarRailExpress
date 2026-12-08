package net.exmo.sre.loading;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;

import java.util.function.BooleanSupplier;

public class SREReceivingLevelScreen extends ReceivingLevelScreen {
    private static final long MIN_DISPLAY_MS = 520L;
    private static final float ENTRY_SECONDS = 0.26F;
    private static final float CARRY_MORPH_SECONDS = 0.45F;

    private final long openedAt = Util.getMillis();
    private final boolean continuingChain = TrainLoadingPresentation.isContinuingDeparture();
    private final boolean hadCompletedPunches = TrainLoadingPresentation.lastDepartureProgress() >= 0.85F;
    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private boolean handoffOverlayArmed;

    public SREReceivingLevelScreen(BooleanSupplier levelReceived, Reason reason) {
        super(levelReceived, reason);
    }

    @Override
    public void tick() {
        long elapsedMs = Util.getMillis() - openedAt;
        if (MidnightWindowRenderer.motionEnabled() && elapsedMs < MIN_DISPLAY_MS) {
            return;
        }
        super.tick();
    }

    @Override
    public void onClose() {
        handoffOverlayArmed = true;
        super.onClose();
        if (minecraft != null && minecraft.level != null && minecraft.screen == null
                && minecraft.getOverlay() == null && MidnightWindowRenderer.motionEnabled()) {
            String status = TrainLoadingPresentation.text("multiplayer.downloadingTerrain", "Loading terrain");
            minecraft.setOverlay(new DepartureExitOverlay(minecraft, status));
        }
        TrainLoadingPresentation.clearDepartureChain();
    }

    @Override
    public void removed() {
        super.removed();
        if (!handoffOverlayArmed) {
            TrainLoadingPresentation.clearDepartureChain();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        clock.tick();
        float localTime = clock.elapsed();
        float time = TrainLoadingPresentation.continuousSeconds();
        boolean motion = MidnightWindowRenderer.motionEnabled();

        MidnightWindowRenderer.render(graphics, MidnightWindowRenderer.STORM, time, time * 0.36F, 0.36F);

        float entry = continuingChain || !motion ? 1.0F : LoadingFx.smoothstep(localTime / ENTRY_SECONDS);
        TrainLoadingPresentation.letterbox(graphics, 1.0F - entry);

        float carryLit = hadCompletedPunches && motion
                ? 1.0F - LoadingFx.smoothstep(localTime / CARRY_MORPH_SECONDS) : 0;
        float uiScale = 0.97F + 0.03F * entry;
        String status = TrainLoadingPresentation.text("multiplayer.downloadingTerrain", "Loading terrain");
        TrainLoadingPresentation.renderDeparture(graphics, time, -1, 0, carryLit, entry, uiScale, status);
        TrainLoadingPresentation.markDepartureFrame(-1);
    }
}
