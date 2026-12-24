package io.wifi.starrailexpress.client.gui.lobby;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.exmo.sre.loading.CinemaUiBridge;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * <b>午夜天文深井巨轮 · 统一跨屏星环与黄铜流光过场引擎</b>。
 *
 * <p>
 * 彻底取代已废弃的 CRT 闪屏空壳，为全部大厅子页提供两种超轻量、零黑场卡顿、ModernUI 深度安全的过场：
 * <ul>
 *     <li>{@link #playIrisReveal(int)}（200ms）：承接主轮 340ms 深井穿屏推镜，曜石暗金幕帘柔和消散并绽放一枚星环；</li>
 *     <li>{@link #playRailSlide(int, int)}（165ms）：子页间通过联轨横向快跳时的方向性黄铜拉丝扫光，零遮挡、即点即用。</li>
 * </ul>
 * 关闭菜单动画或开启 {@code ultraPerfMode} 时自动零开销跳过。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class HorologiumTransition {

    private enum Mode { NONE, IRIS_REVEAL, RAIL_SLIDE }

    private static final float IRIS_MS = 200.0F;
    private static final float SLIDE_MS = 165.0F;

    private static Mode mode = Mode.NONE;
    private static long startMs;
    private static int accentColor = SRETheme.GILT;
    private static int slideDir = 1;

    private HorologiumTransition() {
    }

    private static boolean animationsDisabled() {
        if (!CinemaUiBridge.motionEnabled()) {
            return true;
        }
        SREClientConfig cfg = SREClientConfig.instance();
        return cfg != null && cfg.isUltraPerfMode();
    }

    /** 从巨轮穿屏推镜进入子页时播放 200ms 曜石星环显影过场。 */
    public static void playIrisReveal(int accent) {
        if (animationsDisabled()) {
            mode = Mode.NONE;
            return;
        }
        mode = Mode.IRIS_REVEAL;
        startMs = System.currentTimeMillis();
        accentColor = accent == 0 ? SRETheme.GILT : accent;
    }

    /** 子页间经由联轨横向跳转时播放 165ms 方向性鎏金扫光过场。 */
    public static void playRailSlide(int direction, int accent) {
        if (animationsDisabled()) {
            mode = Mode.NONE;
            return;
        }
        mode = Mode.RAIL_SLIDE;
        startMs = System.currentTimeMillis();
        slideDir = direction >= 0 ? 1 : -1;
        accentColor = accent == 0 ? SRETheme.GILT : accent;
    }

    public static void clear() {
        mode = Mode.NONE;
    }

    public static boolean isActive() {
        if (mode == Mode.NONE) {
            return false;
        }
        float dur = mode == Mode.IRIS_REVEAL ? IRIS_MS : SLIDE_MS;
        if (System.currentTimeMillis() - startMs >= dur) {
            mode = Mode.NONE;
            return false;
        }
        return true;
    }

    /** 在子页渲染最末层绘制过场（抬高 Z=430 + flush，杜绝与 ModernUI 阴影文字冲突）。 */
    public static void render(GuiGraphics g, int width, int height) {
        if (!isActive() || width <= 0 || height <= 0) {
            return;
        }
        float dur = mode == Mode.IRIS_REVEAL ? IRIS_MS : SLIDE_MS;
        float t = Mth.clamp((System.currentTimeMillis() - startMs) / dur, 0.0F, 1.0F);
        float ease = SRETheme.easeOutCubic(t);
        float inv = 1.0F - ease;

        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 430.0F);
        try {
            if (mode == Mode.IRIS_REVEAL) {
                renderIrisReveal(g, width, height, ease, inv);
            } else if (mode == Mode.RAIL_SLIDE) {
                renderRailSlide(g, width, height, ease, inv);
            }
        } finally {
            g.pose().popPose();
        }
    }

    private static void renderIrisReveal(GuiGraphics g, int width, int height, float ease, float inv) {
        // 承接主轮 0xFF0A0912 穿屏收尾幕帘并丝滑消散
        float veilAlpha = inv * inv * 0.80F;
        if (veilAlpha > 0.01F) {
            g.fill(0, 0, width, height, SRETheme.withAlpha(0xFF0A0912, veilAlpha));
        }
        float cx = width * 0.5F;
        float cy = height * 0.5F;
        float minR = Math.min(width, height) * 0.12F;
        float maxR = Math.max(width, height) * 0.66F;
        float r = Mth.lerp(ease, minR, maxR);
        float ringA = Mth.sin(ease * Mth.PI) * 0.72F;
        if (ringA > 0.015F) {
            BufferBuilder fx = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            CinemaUiBridge.putRing(fx, m, cx, cy, Math.max(1.0F, r - 2.6F), r,
                    SRETheme.withAlpha(accentColor, ringA), 44);
            CinemaUiBridge.putRing(fx, m, cx, cy, Math.max(1.0F, r * 0.92F - 1.2F), r * 0.92F,
                    SRETheme.withAlpha(0xFFFFF2C8, ringA * 0.45F), 36);
            CinemaUiBridge.finishBatch(fx, true);
        }
    }

    private static void renderRailSlide(GuiGraphics g, int width, int height, float ease, float inv) {
        float beamW = Math.max(84.0F, width * 0.16F);
        float startX = slideDir > 0 ? -beamW : (width + beamW);
        float endX = slideDir > 0 ? (width + beamW) : -beamW;
        float centerX = Mth.lerp(ease, startX, endX);
        float alpha = Mth.sin(ease * Mth.PI) * 0.34F;
        if (alpha <= 0.01F) {
            return;
        }
        BufferBuilder fx = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int zero = SRETheme.withAlpha(accentColor, 0.0F);
        int peak = SRETheme.withAlpha(accentColor, alpha);
        CinemaUiBridge.putHGradient(fx, m, centerX - beamW * 0.5F, 0, centerX, height, zero, peak);
        CinemaUiBridge.putHGradient(fx, m, centerX, 0, centerX + beamW * 0.5F, height, peak, zero);
        // 顶部与底部同步闪过极细黄铜轨丝
        int linePeak = SRETheme.withAlpha(0xFFFFF0BE, inv * 0.85F);
        CinemaUiBridge.putHGradient(fx, m, 0, 0, width * 0.5F, 2, zero, linePeak);
        CinemaUiBridge.putHGradient(fx, m, width * 0.5F, 0, width, 2, linePeak, zero);
        CinemaUiBridge.finishBatch(fx, true);
    }
}
