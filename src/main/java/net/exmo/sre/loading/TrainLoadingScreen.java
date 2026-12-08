package net.exmo.sre.loading;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.progress.StoringChunkProgressListener;
import net.minecraft.util.Mth;

import java.util.function.BooleanSupplier;

public class TrainLoadingScreen extends Screen {
    private static final long SAFETY_TIMEOUT_MS = 30_000;
    private final StoringChunkProgressListener progressListener;
    private final BooleanSupplier levelReceived;
    private final long createdAt = Util.getMillis();
    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private long lastNarration = -1;
    private long finishAt = -1;
    private boolean done;
    private int lastPunch;
    private float punchFlash;

    public TrainLoadingScreen(StoringChunkProgressListener progressListener, BooleanSupplier levelReceived) {
        super(Component.translatable("screen.starrailexpress.loading.title"));
        this.progressListener = progressListener;
        this.levelReceived = levelReceived;
    }

    @Override
    public boolean shouldCloseOnEsc() { return false; }

    @Override
    protected boolean shouldNarrateNavigation() { return false; }

    @Override
    public boolean isPauseScreen() { return true; }

    @Override
    public void removed() {
        done = true;
        triggerImmediateNarration(true);
    }

    @Override
    public void tick() {
        long now = Util.getMillis();
        if (now - createdAt > SAFETY_TIMEOUT_MS) {
            onClose();
            return;
        }
        if (finishAt < 0 && levelReceived.getAsBoolean()) finishAt = now;
        if (finishAt >= 0 && now - finishAt > 350) {
            onClose();
            return;
        }
        if (now - lastNarration > 2000) {
            lastNarration = now;
            triggerImmediateNarration(true);
        }
    }

    @Override
    protected void updateNarratedWidget(NarrationElementOutput out) {
        out.add(NarratedElementType.TITLE, done ? Component.translatable("narrator.loading.done")
                : progressListener == null ? Component.translatable("loading.world.generating")
                : Component.translatable("loading.progress", progress()));
    }

    private int progress() { return Mth.clamp(progressListener.getProgress(), 0, 100); }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        float dt = clock.tick(), time = clock.elapsed();
        MidnightWindowRenderer.render(graphics, MidnightWindowRenderer.STORM, time, time * 0.36F, 0.36F);
        TrainLoadingPresentation.letterbox(graphics, 0);
        float progress = finishAt >= 0 ? 1 : progressListener == null ? -1 : progress() / 100F;
        int punch = Mth.floor(Math.max(0, progress) * TrainLoadingPresentation.PUNCH_COUNT);
        if (punch > lastPunch) punchFlash = 1;
        lastPunch = punch;
        TrainLoadingPresentation.renderDeparture(graphics, time, progress,
                MidnightWindowRenderer.motionEnabled() ? punchFlash : 0,
                TrainLoadingPresentation.text("loading.world.generating", "Generating world"));
        punchFlash = Math.max(0, punchFlash - dt * 3.8F);
    }
}
