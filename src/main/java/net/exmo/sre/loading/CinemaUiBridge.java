package net.exmo.sre.loading;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.humbleui.skija.Canvas;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.function.Consumer;

/**
 * 面向游戏内 2D 剧场演出与统一 UI 引擎的公开桥接层。
 *
 * <p>零侵入复用主标题/加载页的 Skija 3× 矢量车厢、高清字距排版、OpenGL Additive 光影批处理、
 * 径向冲光、宽银幕黑边与二阶物理弹簧，绝不修改主标题或进世界前界面的任何原有行为。</p>
 */
@Environment(EnvType.CLIENT)
public final class CinemaUiBridge {

    public static boolean fast() {
        return io.wifi.starrailexpress.SREClientConfig.instance().ultraPerfMode;
    }

    public static VertexConsumer quads(GuiGraphics g) {
        return g.bufferSource().getBuffer(CinemaLayer.QUADS);
    }

    public static VertexConsumer quads(GuiGraphics g, boolean additive) {
        return g.bufferSource().getBuffer(additive ? CinemaLayer.ADDITIVE : CinemaLayer.QUADS);
    }

    public static VertexConsumer triangles(GuiGraphics g, boolean additive) {
        return g.bufferSource().getBuffer(additive ? CinemaLayer.LIGHT : CinemaLayer.TRIANGLES);
    }

    public static void corners(BakedArt art, GuiGraphics g, float x, float y, float w, float h, float size, int color) {
        art.texture.drawFourRotatedCorners(g, x, y, w, h, size, color);
    }

    public enum SpriteId {
        OUTER_DIAL(CinemaVectorAssets.Sprite.OUTER_DIAL),
        INNER_DIAL(CinemaVectorAssets.Sprite.INNER_DIAL),
        ARC(CinemaVectorAssets.Sprite.ARC),
        HALO(CinemaVectorAssets.Sprite.HALO),
        SHEEN(CinemaVectorAssets.Sprite.SHEEN),
        SEAL(CinemaVectorAssets.Sprite.SEAL),
        DIAMOND(CinemaVectorAssets.Sprite.DIAMOND),
        PUNCH(CinemaVectorAssets.Sprite.PUNCH),
        CORNER(CinemaVectorAssets.Sprite.CORNER),
        CAR_CABOOSE(CinemaVectorAssets.Sprite.CAR_CABOOSE),
        CAR_DISPATCH(CinemaVectorAssets.Sprite.CAR_DISPATCH),
        CAR_DINING(CinemaVectorAssets.Sprite.CAR_DINING),
        CAR_SLEEPER(CinemaVectorAssets.Sprite.CAR_SLEEPER),
        CAR_LOCOMOTIVE(CinemaVectorAssets.Sprite.CAR_LOCOMOTIVE);

        final CinemaVectorAssets.Sprite backing;

        SpriteId(CinemaVectorAssets.Sprite backing) {
            this.backing = backing;
        }
    }

    /** 离屏 Skija 烘焙纹理句柄（自带安全释放与着色绘制）。 */
    public static final class BakedArt {
        private final CinemaTexture texture;

        private BakedArt(CinemaTexture texture) {
            this.texture = texture;
        }

        public int pixelWidth() {
            return texture.width();
        }

        public int pixelHeight() {
            return texture.height();
        }

        public net.minecraft.resources.ResourceLocation textureId() {
            return texture.id();
        }

        public void draw(GuiGraphics graphics, int x, int y, int width, int height, int argbColor) {
            texture.draw(graphics, x, y, width, height, argbColor, false);
        }

        public void draw(GuiGraphics graphics, int x, int y, int width, int height, int argbColor, boolean mirrored) {
            texture.draw(graphics, x, y, width, height, argbColor, mirrored);
        }

        public void drawRotated(GuiGraphics graphics, float cx, float cy, float width, float height,
                                float degrees, int argbColor) {
            if (width <= 0.5F || height <= 0.5F || (argbColor >>> 24) == 0) {
                return;
            }
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(cx, cy, 0.0F);
            if (degrees != 0.0F) {
                pose.mulPose(new Quaternionf().rotationZ(degrees * Mth.DEG_TO_RAD));
            }
            texture.draw(graphics, Math.round(-width * 0.5F), Math.round(-height * 0.5F),
                    Math.max(1, Math.round(width)), Math.max(1, Math.round(height)), argbColor, false);
            pose.popPose();
        }

        public void release(Minecraft client) {
            if (client != null) {
                texture.release(client);
            }
        }
    }

    /** 二阶物理阻尼弹簧（复用主标题屏同款物理手感）。 */
    public static final class Spring {
        private final LoadingFx.Spring delegate;

        public Spring(float initial, float stiffness, float damping) {
            this.delegate = new LoadingFx.Spring(initial, stiffness, damping);
        }

        public float step(float target, float dtSeconds) {
            return delegate.step(target, Mth.clamp(dtSeconds, 0.0F, 0.05F));
        }

        public void snap(float target) {
            delegate.snap(target);
        }
    }

    /** 平滑帧时钟与密度自适应缩放。 */
    public static final class FrameClock {
        private final LoadingFx.FrameClock delegate = new LoadingFx.FrameClock();

        public float tick() {
            return delegate.tick();
        }

        public float elapsed() {
            return delegate.elapsed();
        }

        public float densityScale() {
            return delegate.densityScale();
        }
    }

    private CinemaUiBridge() {
    }

    /** 离屏 Skija 烘焙新矢量图元；在极少数环境 Skija 不可用时返回 {@code null}。 */
    @Nullable
    public static BakedArt bakeSkija(String name, int logicalW, int logicalH, int oversample, Consumer<Canvas> painter) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || logicalW <= 0 || logicalH <= 0 || oversample <= 0) {
            return null;
        }
        try {
            CinemaTexture tex = CinemaTexture.bake(client, name, logicalW * oversample, logicalH * oversample, canvas -> {
                canvas.scale(oversample, oversample);
                painter.accept(canvas);
            });
            return new BakedArt(tex);
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    public static float continuousSeconds() {
        return TrainLoadingPresentation.continuousSeconds();
    }

    public static boolean motionEnabled() {
        return MidnightWindowRenderer.motionEnabled();
    }

    public static int barHeight(int screenHeight) {
        return TrainLoadingPresentation.barHeight(screenHeight);
    }

    public static void drawLetterbox(GuiGraphics graphics, float opening) {
        TrainLoadingPresentation.letterbox(graphics, Mth.clamp(opening, 0.0F, 1.0F));
    }

    public static void drawDivider(GuiGraphics graphics, int centerX, int y, int span, float alpha) {
        if (span <= 8 || alpha <= 0.01F) {
            return;
        }
        TrainLoadingPresentation.divider(graphics, centerX, y, span, Mth.clamp(alpha, 0.0F, 1.0F));
    }

    public static void drawDiamond(GuiGraphics graphics, int cx, int cy, int size, int color) {
        if (size <= 0 || (color >>> 24) == 0) {
            return;
        }
        TrainLoadingPresentation.diamond(graphics, cx, cy, size, color);
    }

    public static boolean drawSprite(GuiGraphics graphics, SpriteId id, int x, int y, int width, int height, int color) {
        return drawSprite(graphics, id, x, y, width, height, color, false);
    }

    public static boolean drawSprite(GuiGraphics graphics, SpriteId id, int x, int y, int width, int height,
                                     int color, boolean mirrored) {
        if (id == null || width <= 0 || height <= 0 || (color >>> 24) == 0) {
            return false;
        }
        return CinemaVectorAssets.draw(graphics, id.backing, x, y, width, height, color, mirrored);
    }

    public static boolean drawSpinningSprite(GuiGraphics graphics, SpriteId id, int cx, int cy, int size,
                                             float degrees, int color) {
        if (id == null || size <= 0 || (color >>> 24) == 0) {
            return false;
        }
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(cx, cy, 0.0F);
        if (degrees != 0.0F) {
            pose.mulPose(new Quaternionf().rotationZ(degrees * Mth.DEG_TO_RAD));
        }
        boolean drawn = CinemaVectorAssets.draw(graphics, id.backing, -size / 2, -size / 2, size, size, color);
        pose.popPose();
        return drawn;
    }

    public static void drawHeadline(GuiGraphics graphics, String text, int centerX, int top, int size,
                                    int maxWidth, int color, boolean tracked) {
        if (text == null || text.isBlank() || maxWidth <= 0 || (color >>> 24) < 5) {
            return;
        }
        if (tracked) {
            TitleTypographyAssets.tracked(graphics, text, centerX, top, size, maxWidth, color, true);
        } else {
            TitleTypographyAssets.draw(graphics, text, centerX, top, size, maxWidth, color, true, true);
        }
    }

    public static void drawLeftText(GuiGraphics graphics, String text, int leftX, int top, int size,
                                    int maxWidth, int color, boolean headline) {
        if (text == null || text.isBlank() || maxWidth <= 0 || (color >>> 24) < 5) {
            return;
        }
        TitleTypographyAssets.draw(graphics, text, leftX, top, size, maxWidth, color, false, headline);
    }

    public static void drawRightText(GuiGraphics graphics, String text, int rightX, int top, int size,
                                     int maxWidth, int color) {
        if (text == null || text.isBlank() || maxWidth <= 0 || (color >>> 24) < 5) {
            return;
        }
        TitleTypographyAssets.right(graphics, text, rightX, top, size, maxWidth, color);
    }

    public static void drawHeadlineGlint(GuiGraphics graphics, String text, int centerX, int top, int size,
                                         int maxWidth, float sweep, float alpha) {
        if (!motionEnabled() || text == null || text.isBlank() || alpha <= 0.02F) {
            return;
        }
        TitleTypographyAssets.glint(graphics, text, centerX, top, size, maxWidth, sweep, alpha);
    }

    public static void drawPercentage(GuiGraphics graphics, int percent, int centerX, int top, int size, int color) {
        TitleTypographyAssets.percentage(graphics, Mth.clamp(percent, 0, 100), centerX, top, size, color);
    }

    // ==================== OpenGL 2D 影院光影批处理原语 ====================

    public static void fillRadialGlow(GuiGraphics g, float cx, float cy, float rx, float ry,
                                      int centerColor, int edgeColor, boolean additive) {
        if (!fast()) LoadingFx.fillRadialGlow(g, cx, cy, rx, ry, centerColor, edgeColor, additive);
    }

    public static void drawCinemaVignette(GuiGraphics g, int width, int height, float alpha) {
        if (!fast()) LoadingFx.drawVignette(g, width, height, alpha);
    }

    public static BufferBuilder beginQuads(GuiGraphics g) {
        return LoadingFx.beginQuads(g);
    }

    public static BufferBuilder beginTriangles(GuiGraphics g) {
        return LoadingFx.beginTriangles(g);
    }

    public static void finishBatch(BufferBuilder buffer, boolean additive) {
        LoadingFx.finishBatch(buffer, additive);
    }

    public static void putQuad(VertexConsumer buf, Matrix4f m,
                               float x0, float y0, int c0,
                               float x1, float y1, int c1,
                               float x2, float y2, int c2,
                               float x3, float y3, int c3) {
        LoadingFx.putQuad(buf, m, x0, y0, c0, x1, y1, c1, x2, y2, c2, x3, y3, c3);
    }

    public static void putRect(VertexConsumer buf, Matrix4f m, float x0, float y0, float x1, float y1, int color) {
        LoadingFx.putRect(buf, m, x0, y0, x1, y1, color);
    }

    public static void putVGradient(VertexConsumer buf, Matrix4f m, float x0, float y0, float x1, float y1, int top, int bottom) {
        LoadingFx.putVGradient(buf, m, x0, y0, x1, y1, top, bottom);
    }

    public static void putHGradient(VertexConsumer buf, Matrix4f m, float x0, float y0, float x1, float y1, int left, int right) {
        LoadingFx.putHGradient(buf, m, x0, y0, x1, y1, left, right);
    }

    public static void putTriangle(VertexConsumer buf, Matrix4f m,
                                   float x0, float y0, int c0,
                                   float x1, float y1, int c1,
                                   float x2, float y2, int c2) {
        LoadingFx.putTriangle(buf, m, x0, y0, c0, x1, y1, c1, x2, y2, c2);
    }

    public static void putRadialGlow(VertexConsumer triBuf, Matrix4f m, float cx, float cy, float rx, float ry,
                                     int centerColor, int edgeColor, int segments) {
        LoadingFx.putRadialGlow(triBuf, m, cx, cy, rx, ry, centerColor, edgeColor, segments);
    }

    public static void putRing(VertexConsumer quadBuf, Matrix4f m, float cx, float cy, float innerR, float outerR,
                               int color, int segments) {
        LoadingFx.putRing(quadBuf, m, cx, cy, innerR, outerR, color, segments);
    }

    public static void putDiamond(VertexConsumer quadBuf, Matrix4f m, float cx, float cy, float radius, int color) {
        LoadingFx.putDiamond(quadBuf, m, cx, cy, radius, color);
    }

    public static void putStrokeSegment(VertexConsumer quadBuf, Matrix4f m, float x0, float y0, float x1, float y1,
                                        float thickness, int color) {
        LoadingFx.putStrokeSegment(quadBuf, m, x0, y0, x1, y1, thickness, color);
    }

    /** 绘制一段发光弧环（用于怀表表盘倒计时与站台得票占比弧环）。 */
    public static void putArc(VertexConsumer quadBuf, Matrix4f m, float cx, float cy, float innerR, float outerR,
                              float startDeg, float sweepDeg, int color, int segments) {
        if (outerR <= innerR || Math.abs(sweepDeg) < 0.5F || (color >>> 24) == 0) {
            return;
        }
        int steps = Math.max(4, Math.round(segments * Math.abs(sweepDeg) / 360.0F));
        float stepRad = (sweepDeg * Mth.DEG_TO_RAD) / steps;
        float startRad = startDeg * Mth.DEG_TO_RAD;
        for (int i = 0; i < steps; i++) {
            float a0 = startRad + i * stepRad;
            float a1 = startRad + (i + 1) * stepRad;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            LoadingFx.putQuad(quadBuf, m,
                    cx + c0 * innerR, cy + s0 * innerR, color,
                    cx + c0 * outerR, cy + s0 * outerR, color,
                    cx + c1 * outerR, cy + s1 * outerR, color,
                    cx + c1 * innerR, cy + s1 * innerR, color);
        }
    }
}
