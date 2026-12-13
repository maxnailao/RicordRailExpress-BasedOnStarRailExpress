package io.wifi.starrailexpress.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 血狱棘骸（传承枪皮）击杀后的屏幕边缘红光。
 *
 * <p>由 {@link XueyujihaiKillFx} 的击杀特效处理器触发（服务端只发给击杀者），
 * 只在击杀者客户端绘制：屏幕四周亮起红色渐变光，中心保持透明，约 1.2s 淡出。
 *
 * <p>用 {@link GuiGraphics#fillGradient} + 边缘渐变条实现，不依赖额外贴图/着色器。
 */
@Environment(EnvType.CLIENT)
public final class XueyujihaiKillGlow {

    private XueyujihaiKillGlow() {
    }

    private static final long DURATION_MS = 1200L;
    private static final float MAX_ALPHA = 0.55F;
    private static final int RGB = 0xD01820;
    /** 左/右边缘做多少条 1px 渐变条。 */
    private static final int SIDE_STEPS = 56;

    private static long startNanos = 0L;

    /** 击杀时调用一次。 */
    public static void trigger() {
        startNanos = System.nanoTime();
    }

    /** 由 SREClient 的 HudRenderCallback 每帧调用。 */
    public static void render(GuiGraphics graphics) {
        if (startNanos == 0L) {
            return;
        }
        long elapsed = (System.nanoTime() - startNanos) / 1_000_000L;
        if (elapsed >= DURATION_MS) {
            startNanos = 0L;
            return;
        }
        float t = elapsed / (float) DURATION_MS;
        // 开头 120ms 快速亮起，之后整体淡出；叠加轻微脉冲。
        float rise = Math.min(1.0F, elapsed / 120.0F);
        float pulse = 0.82F + 0.18F * (float) Math.sin(t * Math.PI * 5.0D);
        float alpha = MAX_ALPHA * rise * (1.0F - t) * pulse;
        if (alpha <= 0.0F) {
            return;
        }

        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        int edgeH = Math.max(36, h / 5);
        int edgeW = Math.max(48, w / 6);

        int solid = argb(alpha);
        int clear = RGB; // alpha 0

        // 上/下：垂直渐变到透明。
        graphics.fillGradient(0, 0, w, edgeH, solid, clear);
        graphics.fillGradient(0, h - edgeH, w, h, clear, solid);

        // 左/右：用 1px 竖条做水平渐变。
        for (int i = 0; i < SIDE_STEPS; i++) {
            float k = 1.0F - i / (float) SIDE_STEPS;
            int color = argb(alpha * k);
            int x = (int) (i * (edgeW / (float) SIDE_STEPS));
            graphics.fill(x, 0, x + 1, h, color);
            int xr = w - 1 - x;
            graphics.fill(xr, 0, xr + 1, h, color);
        }
    }

    private static int argb(float alpha) {
        int a = Math.max(0, Math.min(255, (int) (alpha * 255.0F)));
        return (a << 24) | RGB;
    }
}
