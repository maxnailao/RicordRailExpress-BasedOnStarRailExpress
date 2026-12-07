package net.exmo.sre.loading;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Shared animation physics, easing, color math, and native OpenGL vector primitives
 * for all StarRail Express loading screens and the title screen.
 * <p>
 * Uses batched {@link BufferBuilder} geometry instead of per-pixel loops so diagonal
 * light beams, radial glows, chamfered brass cards, and shockwave rings stay smooth
 * at high refresh rates.
 */
@Environment(EnvType.CLIENT)
final class LoadingFx {

    private LoadingFx() {
    }

    // ── Shared midnight-train x vintage-brass palette ────────────────────────
    static final int RAIL_DIM = SreUiStyle.RAIL_DIM;
    static final int RAIL_BRIGHT = SreUiStyle.RAIL_BRIGHT;
    static final int BRASS_BRIGHT = 0xF0C878;
    static final int BRASS_WARM = 0xD9A441;
    static final int BRASS_DEEP = 0x7A5C2E;
    static final int WINDOW_AMBER = 0xFFCE6B;
    static final int EMBER_ORANGE = 0xFF8A3C;
    static final int NIGHT_TOP = 0x060A13;
    static final int NIGHT_MID = 0x0E1626;
    static final int NIGHT_HORIZON = 0x1A2538;
    static final int INK = 0x05070E;
    static final int PANEL_BG = 0x171412;
    static final int PANEL_BG_DEEP = 0x100E0D;
    static final int COPPER_BORDER = 0x4E3D28;

    // ── Frame-time clock with smoothed FPS load factor ───────────────────────

    static final class FrameClock {
        private long lastNanos = -1L;
        private float elapsedSeconds = 0.0F;
        private float smoothedFps = 60.0F;

        /** Advances clock and returns clamped delta seconds (max 0.05s to prevent jumps). */
        float tick() {
            long now = System.nanoTime();
            if (lastNanos < 0L) {
                lastNanos = now;
                return 1.0F / 60.0F;
            }
            float rawDt = (now - lastNanos) * 1.0e-9F;
            lastNanos = now;
            if (rawDt > 0.0005F && rawDt < 0.5F) {
                float instFps = 1.0F / rawDt;
                smoothedFps += (instFps - smoothedFps) * 0.08F;
            }
            float dt = Mth.clamp(rawDt, 0.0F, 0.05F);
            elapsedSeconds += dt;
            return dt;
        }

        void reset() {
            lastNanos = -1L;
            elapsedSeconds = 0.0F;
            smoothedFps = 60.0F;
        }

        float elapsed() {
            return elapsedSeconds;
        }

        /**
         * Particle density budget in [0.45, 1.0]: keeps full density at 45+ FPS and
         * gracefully thins particles on low-spec setups.
         */
        float densityScale() {
            if (smoothedFps >= 45.0F) {
                return 1.0F;
            }
            return Mth.clamp(0.45F + (smoothedFps - 18.0F) / 27.0F * 0.55F, 0.45F, 1.0F);
        }
    }

    // ── Second-order damped spring (frame-rate independent) ──────────────────

    static final class Spring {
        private float value;
        private float velocity;
        private final float stiffness;
        private final float damping;

        Spring(float initial, float stiffness, float damping) {
            this.value = initial;
            this.stiffness = stiffness;
            this.damping = damping;
        }

        float step(float target, float dt) {
            if (dt <= 0.0F) {
                return value;
            }
            // Sub-step above 1/60s to keep high-stiffness springs unconditionally stable.
            int steps = dt > 0.018F ? 2 : 1;
            float h = dt / steps;
            for (int i = 0; i < steps; i++) {
                float accel = (target - value) * stiffness - velocity * damping;
                velocity += accel * h;
                value += velocity * h;
            }
            if (Math.abs(target - value) < 0.0004F && Math.abs(velocity) < 0.0004F) {
                value = target;
                velocity = 0.0F;
            }
            return value;
        }

        void snap(float v) {
            this.value = v;
            this.velocity = 0.0F;
        }

        void impulse(float deltaVelocity) {
            this.velocity += deltaVelocity;
        }

        float value() {
            return value;
        }
    }

    // ── Easing functions ─────────────────────────────────────────────────────

    static float clamp01(float t) {
        return Mth.clamp(t, 0.0F, 1.0F);
    }

    static float smoothstep(float t) {
        t = clamp01(t);
        return t * t * (3.0F - 2.0F * t);
    }

    static float easeOutCubic(float t) {
        float f = 1.0F - clamp01(t);
        return 1.0F - f * f * f;
    }

    static float easeInOutCubic(float t) {
        t = clamp01(t);
        return t < 0.5F
                ? 4.0F * t * t * t
                : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3.0) / 2.0F;
    }

    static float easeOutExpo(float t) {
        t = clamp01(t);
        return t >= 1.0F ? 1.0F : 1.0F - (float) Math.pow(2.0, -10.0 * t);
    }

    static float easeOutBack(float t) {
        t = clamp01(t);
        float c1 = 1.35F;
        float c3 = c1 + 1.0F;
        float f = t - 1.0F;
        return 1.0F + c3 * f * f * f + c1 * f * f;
    }

    static float remapSmooth(float x, float edge0, float edge1) {
        if (edge1 == edge0) {
            return x < edge0 ? 0.0F : 1.0F;
        }
        return smoothstep((x - edge0) / (edge1 - edge0));
    }

    /** Frame-rate independent exponential smoothing factor. */
    static float damp(float current, float target, float speed, float dt) {
        if (dt <= 0.0F) {
            return current;
        }
        return Mth.lerp(1.0F - (float) Math.exp(-speed * dt), current, target);
    }

    // ── Color helpers ────────────────────────────────────────────────────────

    static int withAlpha(int rgb, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    static int multiplyAlpha(int argb, float factor) {
        int baseA = (argb >>> 24) & 0xFF;
        int a = Mth.clamp((int) (baseA * factor), 0, 255);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    static int lerpArgb(float t, int a, int b) {
        t = clamp01(t);
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return ((int) Mth.lerp(t, aa, ba) << 24)
                | ((int) Mth.lerp(t, ar, br) << 16)
                | ((int) Mth.lerp(t, ag, bg) << 8)
                | (int) Mth.lerp(t, ab, bb);
    }

    // ── Low-level OpenGL batch helpers ───────────────────────────────────────

    static BufferBuilder beginQuads(GuiGraphics g, boolean additive) {
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        if (additive) {
            RenderSystem.blendFunc(
                    com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                    com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    static BufferBuilder beginTriangles(GuiGraphics g, boolean additive) {
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        if (additive) {
            RenderSystem.blendFunc(
                    com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                    com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        return Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
    }

    static void finishBatch(BufferBuilder buffer) {
        MeshData mesh = buffer.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    static void putQuad(BufferBuilder buf, Matrix4f m,
                        float x0, float y0, int c0,
                        float x1, float y1, int c1,
                        float x2, float y2, int c2,
                        float x3, float y3, int c3) {
        buf.addVertex(m, x0, y0, 0.0F).setColor(c0);
        buf.addVertex(m, x1, y1, 0.0F).setColor(c1);
        buf.addVertex(m, x2, y2, 0.0F).setColor(c2);
        buf.addVertex(m, x3, y3, 0.0F).setColor(c3);
    }

    static void putRect(BufferBuilder buf, Matrix4f m,
                        float x0, float y0, float x1, float y1, int color) {
        putQuad(buf, m, x0, y0, color, x0, y1, color, x1, y1, color, x1, y0, color);
    }

    static void putHGradient(BufferBuilder buf, Matrix4f m,
                             float x0, float y0, float x1, float y1, int left, int right) {
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        putQuad(buf, m, x0, y0, left, x0, y1, left, x1, y1, right, x1, y0, right);
    }

    static void putVGradient(BufferBuilder buf, Matrix4f m,
                             float x0, float y0, float x1, float y1, int top, int bottom) {
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        putQuad(buf, m, x0, y0, top, x0, y1, bottom, x1, y1, bottom, x1, y0, top);
    }

    static void putTriangle(BufferBuilder buf, Matrix4f m,
                            float x0, float y0, int c0,
                            float x1, float y1, int c1,
                            float x2, float y2, int c2) {
        buf.addVertex(m, x0, y0, 0.0F).setColor(c0);
        buf.addVertex(m, x1, y1, 0.0F).setColor(c1);
        buf.addVertex(m, x2, y2, 0.0F).setColor(c2);
    }

    static void putRadialGlow(BufferBuilder triBuf, Matrix4f m,
                              float cx, float cy, float rx, float ry,
                              int centerColor, int edgeColor, int segments) {
        if (rx <= 0.5F || ry <= 0.5F) {
            return;
        }
        float step = (float) (Math.PI * 2.0 / segments);
        for (int i = 0; i < segments; i++) {
            float a0 = i * step;
            float a1 = (i + 1) * step;
            putTriangle(triBuf, m,
                    cx, cy, centerColor,
                    cx + Mth.cos(a0) * rx, cy + Mth.sin(a0) * ry, edgeColor,
                    cx + Mth.cos(a1) * rx, cy + Mth.sin(a1) * ry, edgeColor);
        }
    }

    static void putRing(BufferBuilder quadBuf, Matrix4f m,
                        float cx, float cy, float innerR, float outerR,
                        int color, int segments) {
        if (outerR <= innerR || ((color >>> 24) & 0xFF) == 0) {
            return;
        }
        float step = (float) (Math.PI * 2.0 / segments);
        for (int i = 0; i < segments; i++) {
            float a0 = i * step;
            float a1 = (i + 1) * step;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putQuad(quadBuf, m,
                    cx + c0 * innerR, cy + s0 * innerR, color,
                    cx + c0 * outerR, cy + s0 * outerR, color,
                    cx + c1 * outerR, cy + s1 * outerR, color,
                    cx + c1 * innerR, cy + s1 * innerR, color);
        }
    }

    static void putDiamond(BufferBuilder quadBuf, Matrix4f m,
                           float cx, float cy, float radius, int color) {
        putQuad(quadBuf, m,
                cx, cy - radius, color,
                cx - radius, cy, color,
                cx, cy + radius, color,
                cx + radius, cy, color);
    }

    // ── Single-call high-level vector primitives ─────────────────────────────

    static void fillQuad(GuiGraphics g,
                         float x0, float y0, int c0,
                         float x1, float y1, int c1,
                         float x2, float y2, int c2,
                         float x3, float y3, int c3,
                         boolean additive) {
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buf = beginQuads(g, additive);
        putQuad(buf, m, x0, y0, c0, x1, y1, c1, x2, y2, c2, x3, y3, c3);
        finishBatch(buf);
    }

    static void hGradient(GuiGraphics g, float x0, float y0, float x1, float y1, int left, int right) {
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buf = beginQuads(g, false);
        putHGradient(buf, m, x0, y0, x1, y1, left, right);
        finishBatch(buf);
    }

    static void vGradient(GuiGraphics g, float x0, float y0, float x1, float y1, int top, int bottom) {
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buf = beginQuads(g, false);
        putVGradient(buf, m, x0, y0, x1, y1, top, bottom);
        finishBatch(buf);
    }

    static void fillRadialGlow(GuiGraphics g, float cx, float cy, float rx, float ry,
                               int centerColor, int edgeColor, boolean additive) {
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buf = beginTriangles(g, additive);
        putRadialGlow(buf, m, cx, cy, rx, ry, centerColor, edgeColor, 24);
        finishBatch(buf);
    }

    static void drawRing(GuiGraphics g, float cx, float cy, float innerR, float outerR,
                         int color, boolean additive) {
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buf = beginQuads(g, additive);
        putRing(buf, m, cx, cy, innerR, outerR, color, 28);
        finishBatch(buf);
    }

    /**
     * Draws a diagonal brass shimmer sweep clipped to [x, x+w] x [y, y+h].
     *
     * @param progress 0..1 sweep travel across the rectangle
     */
    static void drawDiagonalSweep(GuiGraphics g, float x, float y, float w, float h,
                                  float progress, float bandWidth, int rgb, float maxAlpha) {
        if (progress <= 0.0F || progress >= 1.0F || maxAlpha <= 0.005F) {
            return;
        }
        float slant = h * 0.42F;
        float center = Mth.lerp(progress, x - bandWidth - slant, x + w + bandWidth + slant);
        float half = bandWidth * 0.5F;

        int edge = withAlpha(rgb, 0.0F);
        int core = withAlpha(rgb, maxAlpha);

        // Two adjacent quads (leading & trailing falloff) clamped visually via scissor by caller
        // or kept tightly aligned inside card bounds.
        float topL = Mth.clamp(center - half + slant * 0.5F, x, x + w);
        float topC = Mth.clamp(center + slant * 0.5F, x, x + w);
        float topR = Mth.clamp(center + half + slant * 0.5F, x, x + w);

        float botL = Mth.clamp(center - half - slant * 0.5F, x, x + w);
        float botC = Mth.clamp(center - slant * 0.5F, x, x + w);
        float botR = Mth.clamp(center + half - slant * 0.5F, x, x + w);

        Matrix4f m = g.pose().last().pose();
        BufferBuilder buf = beginQuads(g, true);
        putQuad(buf, m, topL, y, edge, botL, y + h, edge, botC, y + h, core, topC, y, core);
        putQuad(buf, m, topC, y, core, botC, y + h, core, botR, y + h, edge, topR, y, edge);
        finishBatch(buf);
    }

    /**
     * Draws a vintage brass railway-ticket chamfered panel (cut corners + subtle gradient + border).
     */
    static void drawTicketPanel(GuiGraphics g, float x, float y, float w, float h,
                                float cut, int topBg, int botBg, int borderColor, float topHighlightAlpha) {
        float c = Math.min(cut, Math.min(w, h) * 0.35F);
        Matrix4f m = g.pose().last().pose();

        // Fill body as 3 horizontal strips (top chamfer, middle rect, bottom chamfer)
        BufferBuilder buf = beginQuads(g, false);
        int midTop = lerpArgb(c / Math.max(h, 1.0F), topBg, botBg);
        int midBot = lerpArgb(1.0F - c / Math.max(h, 1.0F), topBg, botBg);

        if (c > 0.5F) {
            putQuad(buf, m,
                    x + c, y, topBg,
                    x, y + c, midTop,
                    x + w, y + c, midTop,
                    x + w - c, y, topBg);
            putQuad(buf, m,
                    x, y + c, midTop,
                    x, y + h - c, midBot,
                    x + w, y + h - c, midBot,
                    x + w, y + c, midTop);
            putQuad(buf, m,
                    x, y + h - c, midBot,
                    x + c, y + h, botBg,
                    x + w - c, y + h, botBg,
                    x + w, y + h - c, midBot);
        } else {
            putVGradient(buf, m, x, y, x + w, y + h, topBg, botBg);
        }

        // Top inner warm brass glint
        if (topHighlightAlpha > 0.005F) {
            int hl = withAlpha(BRASS_BRIGHT, topHighlightAlpha);
            int hlZero = withAlpha(BRASS_BRIGHT, 0.0F);
            float midX = x + w * 0.5F;
            putHGradient(buf, m, x + c + 2, y + 1, midX, y + 2, hlZero, hl);
            putHGradient(buf, m, midX, y + 1, x + w - c - 2, y + 2, hl, hlZero);
        }

        // Crisp 1px chamfered perimeter border
        if (((borderColor >>> 24) & 0xFF) > 0) {
            float t = 1.0F;
            // Top & bottom straight segments
            putRect(buf, m, x + c, y, x + w - c, y + t, borderColor);
            putRect(buf, m, x + c, y + h - t, x + w - c, y + h, borderColor);
            // Left & right straight segments
            putRect(buf, m, x, y + c, x + t, y + h - c, borderColor);
            putRect(buf, m, x + w - t, y + c, x + w, y + h - c, borderColor);
            // 4 diagonal corner chamfers
            if (c > 0.5F) {
                putStrokeSegment(buf, m, x, y + c, x + c, y, t, borderColor);
                putStrokeSegment(buf, m, x + w - c, y, x + w, y + c, t, borderColor);
                putStrokeSegment(buf, m, x + w, y + h - c, x + w - c, y + h, t, borderColor);
                putStrokeSegment(buf, m, x + c, y + h, x, y + h - c, t, borderColor);
            }
        }
        finishBatch(buf);
    }

    static void putStrokeSegment(BufferBuilder buf, Matrix4f m,
                                 float x0, float y0, float x1, float y1,
                                 float thickness, int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.001F) {
            return;
        }
        float nx = -dy / len * (thickness * 0.5F);
        float ny = dx / len * (thickness * 0.5F);
        putQuad(buf, m,
                x0 + nx, y0 + ny, color,
                x0 - nx, y0 - ny, color,
                x1 - nx, y1 - ny, color,
                x1 + nx, y1 + ny, color);
    }

    /**
     * Draws an ornamental brass rule: fading horizontal wings flanking a central diamond.
     */
    static void drawBrassDivider(GuiGraphics g, float cx, float y, float halfWidth, float alpha) {
        if (alpha <= 0.01F || halfWidth <= 4.0F) {
            return;
        }
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buf = beginQuads(g, false);
        int edge = withAlpha(BRASS_WARM, 0.0F);
        int mid = withAlpha(BRASS_WARM, 0.72F * alpha);
        int gem = withAlpha(BRASS_BRIGHT, 0.95F * alpha);
        float gap = 7.0F;
        if (halfWidth > gap + 2.0F) {
            putHGradient(buf, m, cx - halfWidth, y, cx - gap, y + 1.0F, edge, mid);
            putHGradient(buf, m, cx + gap, y, cx + halfWidth, y + 1.0F, mid, edge);
        }
        putDiamond(buf, m, cx, y + 0.5F, 3.2F, gem);
        finishBatch(buf);
    }

    /**
     * Cinematic top + bottom + subtle side vignette with a faint warm brass bottom wash.
     */
    static void drawVignette(GuiGraphics g, int w, int h, float alpha) {
        if (alpha <= 0.005F) {
            return;
        }
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buf = beginQuads(g, false);
        float topH = h * 0.28F;
        float botH = h * 0.42F;
        float sideW = w * 0.14F;

        putVGradient(buf, m, 0, 0, w, topH,
                withAlpha(INK, 0.68F * alpha), withAlpha(INK, 0.0F));
        putVGradient(buf, m, 0, h - botH, w, h,
                withAlpha(INK, 0.0F), withAlpha(INK, 0.84F * alpha));
        putHGradient(buf, m, 0, 0, sideW, h,
                withAlpha(INK, 0.42F * alpha), withAlpha(INK, 0.0F));
        putHGradient(buf, m, w - sideW, 0, w, h,
                withAlpha(INK, 0.0F), withAlpha(INK, 0.42F * alpha));
        // Subtle warm brass horizon glow at bottom
        putVGradient(buf, m, 0, h * 0.70F, w, h,
                withAlpha(BRASS_WARM, 0.0F), withAlpha(BRASS_WARM, 0.09F * alpha));
        finishBatch(buf);
    }

    static void drawCenteredScaled(GuiGraphics g, Font font,
                                   String text, float cx, float y, float scale, int argb) {
        if (((argb >>> 24) & 0xFF) <= 2) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(cx, y, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(font, text, -font.width(text) / 2, 0, argb, true);
        g.pose().popPose();
    }

    static void drawScaled(GuiGraphics g, Font font,
                           String text, float x, float y, float scale, int argb, boolean shadow) {
        if (((argb >>> 24) & 0xFF) <= 2) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(font, text, 0, 0, argb, shadow);
        g.pose().popPose();
    }

    // ── Textured 2D/3D-perspective quad primitives (for Skija baked layers) ──

    /**
     * Draws a texture onto an arbitrary 4-corner quad (supports rotation, perspective tilt,
     * and sub-pixel smooth motion without jitter).
     */
    static void drawTexturedQuad(GuiGraphics g, net.minecraft.resources.ResourceLocation texture,
                                 float x0, float y0, float x1, float y1,
                                 float x2, float y2, float x3, float y3,
                                 int color) {
        if (((color >>> 24) & 0xFF) <= 1) {
            return;
        }
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, texture);
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(
                VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(m, x0, y0, 0.0F).setUv(0.0F, 0.0F).setColor(color);
        buf.addVertex(m, x1, y1, 0.0F).setUv(0.0F, 1.0F).setColor(color);
        buf.addVertex(m, x2, y2, 0.0F).setUv(1.0F, 1.0F).setColor(color);
        buf.addVertex(m, x3, y3, 0.0F).setUv(1.0F, 0.0F).setColor(color);
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /**
     * Draws a texture centered at (cx, cy) with size (w, h), rotation in degrees,
     * subtle 3D keystone perspective (tiltX / tiltY), and tint/alpha color.
     */
    static void drawTransformedTexture(GuiGraphics g, net.minecraft.resources.ResourceLocation texture,
                                       float cx, float cy, float w, float h,
                                       float rotDeg, float perspectivePitch, float perspectiveYaw,
                                       int color) {
        if (((color >>> 24) & 0xFF) <= 1 || w <= 0.5F || h <= 0.5F) {
            return;
        }
        float hw = w * 0.5F;
        float hh = h * 0.5F;
        float rad = rotDeg * ((float) Math.PI / 180.0F);
        float cos = Mth.cos(rad);
        float sin = Mth.sin(rad);

        // Local 4 corners with subtle 3D trapezoid keystone (top narrower when pitched back)
        float topScale = 1.0F - perspectivePitch * 0.085F;
        float botScale = 1.0F + perspectivePitch * 0.055F;
        float leftScale = 1.0F - perspectiveYaw * 0.06F;
        float rightScale = 1.0F + perspectiveYaw * 0.06F;

        float lx0 = -hw * topScale;  float ly0 = -hh * leftScale;
        float lx1 = -hw * botScale;  float ly1 =  hh * leftScale;
        float lx2 =  hw * botScale;  float ly2 =  hh * rightScale;
        float lx3 =  hw * topScale;  float ly3 = -hh * rightScale;

        float x0 = cx + lx0 * cos - ly0 * sin;  float y0 = cy + lx0 * sin + ly0 * cos;
        float x1 = cx + lx1 * cos - ly1 * sin;  float y1 = cy + lx1 * sin + ly1 * cos;
        float x2 = cx + lx2 * cos - ly2 * sin;  float y2 = cy + lx2 * sin + ly2 * cos;
        float x3 = cx + lx3 * cos - ly3 * sin;  float y3 = cy + lx3 * sin + ly3 * cos;

        drawTexturedQuad(g, texture, x0, y0, x1, y1, x2, y2, x3, y3, color);
    }

    /** Draws a soft elliptical contact shadow under an elevated desk prop. */
    static void drawPropShadow(GuiGraphics g, float cx, float cy, float rx, float ry,
                               float rotDeg, float alpha) {
        if (alpha <= 0.005F) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0F);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(rotDeg));
        fillRadialGlow(g, 0.0F, 0.0F, rx, ry,
                withAlpha(0x040305, 0.68F * alpha),
                withAlpha(0x040305, 0.0F), false);
        g.pose().popPose();
    }
}
