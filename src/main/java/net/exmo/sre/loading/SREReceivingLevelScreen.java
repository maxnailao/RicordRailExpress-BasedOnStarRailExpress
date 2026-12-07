package net.exmo.sre.loading;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Midnight-train & vintage-brass receiving-level screen (replaces vanilla {@code ReceivingLevelScreen}).
 * <p>
 * Continues seamlessly from {@link TrainLoadingScreen} by sharing {@link MidnightTrainScene#shared()},
 * while the miniature express cruises continuously across the storm-lit brass railway until chunks arrive.
 */
@Environment(EnvType.CLIENT)
public class SREReceivingLevelScreen extends ReceivingLevelScreen {

    private static final float ENTER_SEC = 0.45F;
    private static final long ELLIPSIS_INTERVAL_MS = 420L;
    private static final long TIP_INTERVAL_MS = 4200L;
    private static final long TIP_FADE_MS = 340L;

    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private final BrassRailProgressRenderer rail = new BrassRailProgressRenderer();

    private final List<Component> tips;
    private int tipIndex;
    private int prevTipIndex;
    private long tipChangedAt;

    private int ellipsis;
    private long lastEllipsisAt;

    public SREReceivingLevelScreen(BooleanSupplier levelReceived, Reason reason) {
        super(levelReceived, reason);
        this.tips = List.of(
                Component.translatable("loading.tip.starrailexpress.1"),
                Component.translatable("loading.tip.starrailexpress.2"),
                Component.translatable("loading.tip.starrailexpress.3"),
                Component.translatable("loading.tip.starrailexpress.4"),
                Component.translatable("loading.tip.starrailexpress.5"));
        this.tipChangedAt = Util.getMillis();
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
    public void tick() {
        super.tick();
        long now = Util.getMillis();
        if (now - lastEllipsisAt > ELLIPSIS_INTERVAL_MS) {
            ellipsis = (ellipsis + 1) % 4;
            lastEllipsisAt = now;
        }
        if (now - tipChangedAt > TIP_INTERVAL_MS) {
            prevTipIndex = tipIndex;
            tipIndex = (tipIndex + 1) % tips.size();
            tipChangedAt = now;
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int w = this.width;
        int h = this.height;
        long now = Util.getMillis();
        float dt = clock.tick();

        float alpha = LoadingFx.smoothstep(clock.elapsed() / ENTER_SEC);

        // 1. Shared continuous midnight blizzard scene
        MidnightTrainScene scene = MidnightTrainScene.shared();
        scene.update(dt, 1.15F);
        scene.renderFullLoadingScene(g, w, h, 1.0F, clock.densityScale());

        // 2. Title & brass emblem
        int cx = w / 2;
        float titleY = h * 0.25F;
        String badge = localizedOrDefault("screen.starrailexpress.loading.badge", "NO. 001  ·  MIDNIGHT EXPRESS");
        LoadingFx.drawCenteredScaled(g, font, badge, cx, titleY - 17.0F, 0.85F,
                LoadingFx.withAlpha(LoadingFx.BRASS_WARM, 0.84F * alpha));

        String titleStr = Component.translatable("screen.starrailexpress.loading.title").getString();
        float titleScale = w < 380 ? 1.55F : 2.0F;
        LoadingFx.drawCenteredScaled(g, font, titleStr, cx, titleY, titleScale,
                LoadingFx.withAlpha(LoadingFx.BRASS_BRIGHT, alpha));

        float bandW = font.width(titleStr) * titleScale + 26.0F;
        float sweep = (clock.elapsed() % 4.2F) / 1.0F;
        if (sweep < 1.0F) {
            LoadingFx.drawDiagonalSweep(g,
                    cx - bandW * 0.5F, titleY - 4.0F,
                    bandW, 24.0F, sweep, 34.0F, LoadingFx.BRASS_BRIGHT, 0.22F * alpha);
        }

        LoadingFx.drawBrassDivider(g, cx, titleY + 25.0F, Math.min(w * 0.26F, 150.0F), alpha);

        // 3. Cruising miniature train along milestone brass railway
        float halfRail = Math.min(w * 0.34F, 310.0F);
        float railX0 = cx - halfRail;
        float railX1 = cx + halfRail;
        float railY = h - Mth.clamp(h * 0.24F, 37.0F, 76.0F);

        String[] stages = {
                localizedOrDefault("loading.stage.starrailexpress.1", "Boarding"),
                localizedOrDefault("loading.stage.starrailexpress.2", "Departure"),
                localizedOrDefault("loading.stage.starrailexpress.3", "Blizzard"),
                localizedOrDefault("loading.stage.starrailexpress.4", "Arrival")
        };
        rail.update(dt, false, 0.0F, railX0, railX1, railY);
        rail.render(g, font, railX0, railX1, railY, false, 0.0F, alpha, 0.0F, stages);

        // 4. Status text above rail + cross-fading tips below
        String status = Component.translatable("loading.world.generating").getString() + ".".repeat(ellipsis);
        LoadingFx.drawCenteredScaled(g, font, status, cx, railY - 21.0F, 0.95F,
                LoadingFx.withAlpha(SreUiStyle.TEXT, 0.94F * alpha));

        drawTips(g, cx, railY + 24.0F, alpha, now);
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
