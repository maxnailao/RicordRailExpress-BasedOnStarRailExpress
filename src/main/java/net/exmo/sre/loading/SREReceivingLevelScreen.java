package net.exmo.sre.loading;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;

/**
 * 星穹铁道风格 —— 进入世界（接收区块）加载界面。
 * <p>
 * 背景全幅播放列车视频（帧序列），叠加暗角、星轨指示器与状态文字。
 * <p>
 * 关键修复：不再调用 {@code super.render}（其会重绘被覆写成纯黑的背景，
 * 把视频盖掉，导致旧版“只看得到文字”），改为完全自绘。
 */
@Environment(EnvType.CLIENT)
public class SREReceivingLevelScreen extends ReceivingLevelScreen {

    // ── 时间线（毫秒） ────────────────────────────────────────
    private static final long ENTER_MS = 650;     // 黑屏淡入

    private static final float VIDEO_FPS = 20.0F;
    private static final FrameAnimationRenderer ANIM = new FrameAnimationRenderer(VIDEO_FPS);

    private final long createdAt;

    private int ellipsis;
    private long lastEllipsisAt;

    public SREReceivingLevelScreen(BooleanSupplier levelReceived, Reason reason) {
        super(levelReceived, reason);
        this.createdAt = Util.getMillis();
    }

    // ── 生命周期 ──────────────────────────────────────────────

    @Override
    protected void init() {
        FrameAnimationRenderer.setInWorld(false);
//        if (!ANIM.hasFrames()) {
//            ANIM.loadFrames();
//        }
        ANIM.reset();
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
        if (now - lastEllipsisAt > 400L) {
            ellipsis = (ellipsis + 1) % 4;
            lastEllipsisAt = now;
        }
    }

    // ── 渲染 ──────────────────────────────────────────────────

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int w = this.width;
        int h = this.height;
        long now = Util.getMillis();

        float alpha = LoadingFx.smoothstep((now - createdAt) / (float) ENTER_MS);

        // ── 背景：黑底 + 列车视频 ─────────────────────────────
        SreUiStyle.renderLoadingBackdrop(g, w, h);
        if (ANIM.hasFrames()) {
            ANIM.render(g, w, h, delta, alpha);
        }
        LoadingFx.drawVignette(g, w, h, alpha);

        // ── 标题 ─────────────────────────────────────────────
        String title = Component.translatable("screen.starrailexpress.loading.title").getString();
        LoadingFx.drawCenteredScaled(g, font, title,
                w / 2, (int) (h * 0.30F), 2.0F, LoadingFx.withAlpha(SreUiStyle.TITLE, alpha));

        // ── 星轨指示器：加载中彗星往复 ───────────
        int half = Math.min(w / 3, 320);
        int cx = w / 2;
        int railY = h - 70;
        float phase = (now % 2600L) / 2600.0F;
        LoadingFx.drawComet(g, cx - half, cx + half, railY, phase, alpha);

        // ── 状态文字 ─────────────────────────────────────────
        String base = Component.translatable("loading.world.generating").getString();
        String text = base + ".".repeat(ellipsis);
        int color = LoadingFx.withAlpha(SreUiStyle.TEXT, alpha);
        g.drawString(font, text, cx - font.width(text) / 2, railY - 16, color, true);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // 背景统一在 render() 中绘制，跳过父类默认背景。
        g.fill(0, 0, width, height, 0xFF000000);
    }
}
