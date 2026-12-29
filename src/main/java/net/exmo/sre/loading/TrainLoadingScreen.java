package net.exmo.sre.loading;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;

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
    private static final long MIN_SWEEP_MS = 680L;
    private static final float MAX_LOAD_RATE = 1.35F;
    private static final float MAX_FINISH_RATE = 1.75F;
    private static final float ENTRY_SECONDS = 0.28F;

    private final StoringChunkProgressListener progressListener;
    private final BooleanSupplier levelReceived;
    private final long createdAt = Util.getMillis();
    private final boolean continuingChain = TrainLoadingPresentation.isContinuingDeparture();
    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private final LoadingFx.Spring progressSpring = new LoadingFx.Spring(0, 76, 18);

    private long lastNarration = -1;
    private long finishAt = -1;
    private boolean done;
    private float displayProgress;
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
        boolean motion = MidnightWindowRenderer.motionEnabled();
        if (finishAt >= 0) {
            boolean swept = !motion || (displayProgress >= 0.99F && now - createdAt >= MIN_SWEEP_MS);
            if (swept && now - finishAt > 240) {
                onClose();
                return;
            }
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
        float dt = clock.tick(), localTime = clock.elapsed();
        float time = TrainLoadingPresentation.continuousSeconds();
        boolean motion = MidnightWindowRenderer.motionEnabled();

        MidnightWindowRenderer.render(graphics, MidnightWindowRenderer.STORM, time, time * 0.36F, 0.36F);

        float entry = continuingChain || !motion ? 1.0F : LoadingFx.smoothstep(localTime / ENTRY_SECONDS);
        TrainLoadingPresentation.letterbox(graphics, 1.0F - entry);

        float renderedProgress;
        if (progressListener == null && finishAt < 0) {
            renderedProgress = -1;
        } else {
            float rawTarget = finishAt >= 0 ? 1.0F : progress() / 100F;
            if (!motion) {
                displayProgress = rawTarget;
            } else {
                float sprung = progressSpring.step(Math.max(displayProgress, rawTarget), dt);
                float maxStep = dt * (finishAt >= 0 || rawTarget >= 0.99F ? MAX_FINISH_RATE : MAX_LOAD_RATE);
                displayProgress = Mth.clamp(Math.min(sprung, displayProgress + maxStep), displayProgress, rawTarget);
            }
            renderedProgress = displayProgress;
        }

        int punch = Mth.floor(Math.max(0, renderedProgress) * TrainLoadingPresentation.PUNCH_COUNT);
        if (punch > lastPunch) punchFlash = 1;
        lastPunch = punch;

        float uiScale = 0.97F + 0.03F * entry;
        TrainLoadingPresentation.renderDeparture(graphics, time, renderedProgress,
                motion ? punchFlash : 0, 0, entry, uiScale,
                TrainLoadingPresentation.text("loading.world.generating", "Generating world"));
        TrainLoadingPresentation.markDepartureFrame(renderedProgress);
        punchFlash = Math.max(0, punchFlash - dt * 3.8F);
        CharaUiMeta.renderLoadingWhisper(graphics, width, height);
    }
}
