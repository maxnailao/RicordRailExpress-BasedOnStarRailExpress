package net.exmo.sre.loading;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import static org.lwjgl.opengl.GL32C.*;

final class LoadingFx {
    private LoadingFx() { }

    static final int BRASS_BRIGHT = 0xF0C878;
    static final int BRASS_WARM = 0xD9A441;
    static final int BRASS_DEEP = 0x7A5C2E;
    static final int WINDOW_AMBER = 0xFFCE6B;
    static final int EMBER_ORANGE = 0xFF8A3C;
    static final int NIGHT_TOP = 0x060A13;
    static final int NIGHT_MID = 0x0E1626;
    static final int NIGHT_HORIZON = 0x1A2538;
    static final int INK = 0x05070E;
    static final int PANEL_BG_DEEP = 0x100E0D;
    static final int COPPER_BORDER = 0x4E3D28;

    static final class FrameClock {
        private long lastNanos;
        private float elapsed;
        private float smoothedFps = 60;

        float tick() {
            long now = System.nanoTime();
            float rawDelta = lastNanos == 0 ? 1F / 60F : (now - lastNanos) * 1.0e-9F;
            if (rawDelta > 0.0005F) smoothedFps = Mth.lerp(0.08F, smoothedFps, 1 / rawDelta);
            float delta = Mth.clamp(rawDelta, 0, 0.05F);
            lastNanos = now;
            elapsed += delta;
            return delta;
        }

        float elapsed() { return elapsed; }

        float densityScale() { return Mth.clamp(smoothedFps / 45, 0.45F, 1); }
    }

    static final class Spring {
        private float value, velocity;
        private final float stiffness, damping;

        Spring(float initial, float stiffness, float damping) {
            value = initial;
            this.stiffness = stiffness;
            this.damping = damping;
        }

        float step(float target, float delta) {
            int steps = Math.max(1, (int) Math.ceil(delta * 120));
            float interval = delta / steps;
            for (int index = 0; index < steps; index++) {
                velocity += ((target - value) * stiffness - velocity * damping) * interval;
                value += velocity * interval;
            }
            if (Math.abs(target - value) < 0.0004F && Math.abs(velocity) < 0.0004F) snap(target);
            return value;
        }

        void snap(float target) { value = target; velocity = 0; }
    }

    static float clamp01(float value) { return Mth.clamp(value, 0, 1); }

    static float smoothstep(float value) {
        float progress = clamp01(value);
        return progress * progress * (3 - 2 * progress);
    }

    static float easeOutQuart(float value) {
        float remaining = 1 - clamp01(value);
        float squared = remaining * remaining;
        return 1 - squared * squared;
    }

    static float easeOutCubic(float value) {
        float remaining = 1 - clamp01(value);
        return 1 - remaining * remaining * remaining;
    }

    static int withAlpha(int rgb, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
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

    static BufferBuilder beginQuads(GuiGraphics graphics) {
        return begin(graphics, VertexFormat.Mode.QUADS);
    }

    static BufferBuilder beginTriangles(GuiGraphics graphics) {
        return begin(graphics, VertexFormat.Mode.TRIANGLES);
    }

    private static BufferBuilder begin(GuiGraphics graphics, VertexFormat.Mode mode) {
        graphics.flush();
        return Tesselator.getInstance().begin(mode, DefaultVertexFormat.POSITION_COLOR);
    }

    static void finishBatch(BufferBuilder buffer, boolean additive) {
        var mesh = buffer.build();
        if (mesh == null) return;
        var shader = RenderSystem.getShader();
        int program = glGetInteger(GL_CURRENT_PROGRAM);
        int vao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        int arrayBuffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        int srcRgb = glGetInteger(GL_BLEND_SRC_RGB), dstRgb = glGetInteger(GL_BLEND_DST_RGB);
        int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        boolean blend = glIsEnabled(GL_BLEND), depth = glIsEnabled(GL_DEPTH_TEST), cull = glIsEnabled(GL_CULL_FACE);
        // Raw state changes leave Minecraft's cached enable flags and blend factors intact.
        try {
            glEnable(GL_BLEND);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_CULL_FACE);
            glBlendFuncSeparate(GL_SRC_ALPHA, additive ? GL_ONE : GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(mesh);
        } finally {
            BufferUploader.reset();
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, arrayBuffer);
            RenderSystem.setShader(() -> shader);
            glUseProgram(program);
            glBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (!blend) glDisable(GL_BLEND);
            if (depth) glEnable(GL_DEPTH_TEST);
            if (cull) glEnable(GL_CULL_FACE);
        }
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

    static void fillRadialGlow(GuiGraphics g, float cx, float cy, float rx, float ry,
                               int centerColor, int edgeColor, boolean additive) {
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buf = beginTriangles(g);
        putRadialGlow(buf, m, cx, cy, rx, ry, centerColor, edgeColor, 24);
        finishBatch(buf, additive);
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

    static void drawVignette(GuiGraphics g, int w, int h, float alpha) {
        if (alpha <= 0.005F) {
            return;
        }
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buf = beginQuads(g);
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
        finishBatch(buf, false);
    }

}
