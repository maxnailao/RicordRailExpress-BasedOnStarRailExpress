package io.wifi.starrailexpress.client.gui.lobby;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import static org.lwjgl.opengl.GL32C.*;

/**
 * <b>午夜天文深井巨轮 · 纯 2D 多景深 2.5D 透视投影与 96 段圆柱内壁渲染引擎</b>。
 *
 * <p>
 * 完全基于纯 2D 数学顶点投影（不引入任何 3D 模型或实体舞台），在 {@code 1920×1080} 逻辑画布上
 * 驱动 6 层景深平面（井底 {@code -152} → 深井齿轮 {@code -108} → 复杂子盘 {@code -58} → 弧桥陀飞轮 {@code -16}
 * → 表圈指针 {@code +18} → 左右弧翼 {@code +48..+72}），并无缝渲染 96 段透视圆柱黄铜内影壁与表壳侧壁。
 * 所有纹理绘制均严格执行 {@code graphics.flush()} + 深度测试隔离，杜绝 ModernUI 阴影文字穿洞叠字。
 * </p>
 */
public final class HorologiumProjection {

    public static final float DESIGN_W = 1920.0F;
    public static final float DESIGN_H = 1080.0F;
    public static final float CENTER_X = 960.0F;
    public static final float CENTER_Y = 556.0F;

    public static final float OUTER_RADIUS = 456.0F;
    public static final float INNER_RADIUS = 398.0F;

    public static final float DEPTH_WELL_FLOOR = -152.0F;
    public static final float DEPTH_CASE_BASE = -124.0F;
    public static final float DEPTH_DEEP_GEARS = -108.0F;
    public static final float DEPTH_SUBDIALS = -58.0F;
    public static final float DEPTH_BRIDGE_TOURB = -16.0F;
    public static final float DEPTH_BEZEL_HANDS = 18.0F;
    public static final float DEPTH_WINGS = 48.0F;

    private static final float DISTANCE = 1660.0F;
    private static final int WALL_SEGMENTS = 96;
    private static final int[][] CORNERS = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
    private static final float[] WALL_COS = new float[WALL_SEGMENTS + 1];
    private static final float[] WALL_SIN = new float[WALL_SEGMENTS + 1];

    static {
        for (int i = 0; i <= WALL_SEGMENTS; i++) {
            double rad = Math.toRadians(i * 180.0 / WALL_SEGMENTS);
            WALL_COS[i] = (float) Math.cos(rad);
            WALL_SIN[i] = (float) Math.sin(rad);
        }
    }

    /** 单个 2.5D 透视平面参数。 */
    public record Plane(float depth, float scale, float tiltDeg, float offsetX, float offsetY, boolean compensateDepth) {
        public Plane(float depth, float scale, float tiltDeg, float offsetX, float offsetY) {
            this(depth, scale, tiltDeg, offsetX, offsetY, true);
        }

        public static Plane at(float depth) {
            return new Plane(depth, 1.0F, 0.0F, 0.0F, 0.0F, true);
        }

        public static Plane disc(float depth, float scale, float tiltDeg) {
            return new Plane(depth, scale, tiltDeg, 0.0F, 0.0F, false);
        }
    }

    private final float scale;
    private final float offsetX;
    private final float offsetY;
    private final boolean reducedPerspective;

    private final double sinYaw;
    private final double cosYaw;
    private final double sinPitch;
    private final double cosPitch;
    private final double sinRoll;
    private final double cosRoll;

    private float cachedTilt = Float.NaN;
    private double sinTilt;
    private double cosTilt;

    private final float[] tmp = new float[2];

    public HorologiumProjection(int screenW, int screenH, float yawDeg, float pitchDeg, boolean reducedMotion) {
        this.scale = Math.min(screenW / DESIGN_W, screenH / DESIGN_H);
        this.offsetX = (screenW - DESIGN_W * scale) * 0.5F;
        this.offsetY = (screenH - DESIGN_H * scale) * 0.5F;
        this.reducedPerspective = reducedMotion || screenW < 420 || screenH < 240;

        float basePitch = reducedPerspective ? 0.0F : 15.5F;
        float effYaw = reducedPerspective ? 0.0F : yawDeg;
        float effPitch = reducedPerspective ? 0.0F : (basePitch + pitchDeg);
        float effRoll = reducedPerspective ? 0.0F : -0.75F;

        this.sinYaw = Math.sin(Math.toRadians(effYaw));
        this.cosYaw = Math.cos(Math.toRadians(effYaw));
        this.sinPitch = Math.sin(Math.toRadians(effPitch));
        this.cosPitch = Math.cos(Math.toRadians(effPitch));
        this.sinRoll = Math.sin(Math.toRadians(effRoll));
        this.cosRoll = Math.cos(Math.toRadians(effRoll));
    }

    public float scale() {
        return scale;
    }

    public float offsetX() {
        return offsetX;
    }

    public float offsetY() {
        return offsetY;
    }

    public float toScreenX(float designX) {
        return offsetX + designX * scale;
    }

    public float toScreenY(float designY) {
        return offsetY + designY * scale;
    }

    /** 将 1920×1080 逻辑平面坐标投影至屏幕坐标。 */
    public void project(float x, float y, Plane plane, float[] out) {
        if (reducedPerspective) {
            float sx = CENTER_X + (x - CENTER_X) * plane.scale() + plane.offsetX();
            float sy = CENTER_Y + (y - CENTER_Y) * plane.scale() + plane.offsetY();
            out[0] = offsetX + sx * scale;
            out[1] = offsetY + sy * scale;
            return;
        }
        float compensation = plane.compensateDepth() ? (1.0F - plane.depth() / 1760.0F) : 1.0F;
        double px = (x - CENTER_X) * plane.scale() * compensation;
        double py = (y - CENTER_Y) * plane.scale() * compensation;
        double depth = plane.depth() * (plane.compensateDepth() ? 1.0 : plane.scale());
        updateTilt(plane.tiltDeg());
        double pz = depth * cosTilt + sinTilt * py;
        py = py * cosTilt - depth * sinTilt;
        double x1 = cosYaw * px + sinYaw * pz;
        double z1 = -sinYaw * px + cosYaw * pz;
        double y1 = cosPitch * py - sinPitch * z1;
        double z2 = sinPitch * py + cosPitch * z1;
        double persp = DISTANCE / Math.max(120.0, DISTANCE - z2);
        float rx = (float) ((x1 * cosRoll - y1 * sinRoll) * persp);
        float ry = (float) ((x1 * sinRoll + y1 * cosRoll) * persp);
        out[0] = offsetX + (CENTER_X + rx + plane.offsetX()) * scale;
        out[1] = offsetY + (CENTER_Y + ry + plane.offsetY()) * scale;
    }

    public float projectX(float x, float y, Plane plane) {
        project(x, y, plane, tmp);
        return tmp[0];
    }

    public float projectY(float x, float y, Plane plane) {
        project(x, y, plane, tmp);
        return tmp[1];
    }

    private void updateTilt(float tiltDeg) {
        if (Float.compare(cachedTilt, tiltDeg) == 0) {
            return;
        }
        cachedTilt = tiltDeg;
        double rad = Math.toRadians(tiltDeg);
        sinTilt = Math.sin(rad);
        cosTilt = Math.cos(rad);
    }

    /** 检测屏幕坐标是否落在给定透视矩形内。 */
    public boolean containsBox(float x0, float y0, float w, float h, Plane plane, double mx, double my) {
        float[] p0 = new float[2], p1 = new float[2], p2 = new float[2], p3 = new float[2];
        project(x0, y0, plane, p0);
        project(x0 + w, y0, plane, p1);
        project(x0 + w, y0 + h, plane, p2);
        project(x0, y0 + h, plane, p3);
        return pointInQuad(mx, my, p0, p1, p2, p3);
    }

    /** 检测屏幕坐标是否落在给定透视圆形内（通过多边形近似，含倾斜椭圆精度）。 */
    public boolean containsCircle(float cx, float cy, float r, Plane plane, double mx, double my) {
        int segs = 24;
        boolean pos = false, neg = false;
        float[] a = new float[2], b = new float[2];
        project(cx + r, cy, plane, a);
        for (int i = 1; i <= segs; i++) {
            double ang = (i * Math.PI * 2.0) / segs;
            project(cx + (float) Math.cos(ang) * r, cy + (float) Math.sin(ang) * r, plane, b);
            double cross = (b[0] - a[0]) * (my - a[1]) - (b[1] - a[1]) * (mx - a[0]);
            pos |= cross > 0;
            neg |= cross < 0;
            a[0] = b[0];
            a[1] = b[1];
        }
        return !(pos && neg);
    }

    private static boolean pointInQuad(double mx, double my, float[] p0, float[] p1, float[] p2, float[] p3) {
        float[][] pts = {p0, p1, p2, p3};
        boolean pos = false, neg = false;
        for (int i = 0; i < 4; i++) {
            float[] a = pts[i];
            float[] b = pts[(i + 1) & 3];
            double cross = (b[0] - a[0]) * (my - a[1]) - (b[1] - a[1]) * (mx - a[0]);
            pos |= cross > 0;
            neg |= cross < 0;
        }
        return !(pos && neg);
    }

    // ══════════════════════════════════════════════════════════════════
    // 透视纹理网格 & 96 段圆柱内/外壁渲染（ModernUI 深度隔离安全）
    // ══════════════════════════════════════════════════════════════════

    public void drawBox(GuiGraphics g, ResourceLocation texId, float x0, float y0, float w, float h,
                        Plane plane, int argb, int subdivisions, boolean additive) {
        drawBoxUv(g, texId, x0, y0, w, h, 0.0F, 0.0F, 1.0F, 1.0F, plane, argb, subdivisions, additive);
    }

    public void drawBoxUv(GuiGraphics g, ResourceLocation texId, float x0, float y0, float w, float h,
                          float u0, float v0, float u1, float v1,
                          Plane plane, int argb, int subdivisions, boolean additive) {
        if (texId == null || w <= 0.5F || h <= 0.5F || (argb >>> 24) < 3) {
            return;
        }
        int subs = Math.max(1, subdivisions);
        withGlState(g, texId, additive, () -> {
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f m = g.pose().last().pose();
            float[] pt = new float[2];
            for (int iy = 0; iy < subs; iy++) {
                for (int ix = 0; ix < subs; ix++) {
                    for (int[] c : CORNERS) {
                        float fx = (ix + c[0]) / (float) subs;
                        float fy = (iy + c[1]) / (float) subs;
                        project(x0 + fx * w, y0 + fy * h, plane, pt);
                        buf.addVertex(m, pt[0], pt[1], 0.0F)
                                .setUv(Mth.lerp(fx, u0, u1), Mth.lerp(fy, v0, v1))
                                .setColor(argb);
                    }
                }
            }
            BufferUploader.drawWithShader(buf.buildOrThrow());
        });
    }

    /** 在指定 2.5D 透视平面上绕中心点旋转并绘制细分无畸变纹理（用于深井齿轮、指针、陀飞轮、月相盘）。 */
    public void drawRotated(GuiGraphics g, ResourceLocation texId, float cx, float cy, float w, float h,
                            float degrees, Plane plane, int argb, int subdivisions, boolean additive) {
        if (texId == null || w <= 0.5F || h <= 0.5F || (argb >>> 24) < 3) {
            return;
        }
        int subs = Math.max(1, subdivisions);
        float rad = degrees * Mth.DEG_TO_RAD;
        float cos = Mth.cos(rad);
        float sin = Mth.sin(rad);
        float hw = w * 0.5F;
        float hh = h * 0.5F;
        withGlState(g, texId, additive, () -> {
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f m = g.pose().last().pose();
            float[] pt = new float[2];
            for (int iy = 0; iy < subs; iy++) {
                for (int ix = 0; ix < subs; ix++) {
                    for (int[] c : CORNERS) {
                        float u = (ix + c[0]) / (float) subs;
                        float v = (iy + c[1]) / (float) subs;
                        float lx = (u - 0.5F) * w;
                        float ly = (v - 0.5F) * h;
                        float wx = cx + lx * cos - ly * sin;
                        float wy = cy + lx * sin + ly * cos;
                        project(wx, wy, plane, pt);
                        buf.addVertex(m, pt[0], pt[1], 0.0F).setUv(u, v).setColor(argb);
                    }
                }
            }
            BufferUploader.drawWithShader(buf.buildOrThrow());
        });
    }

    /**
     * 渲染 96 段真实透视圆柱表壳内影壁（Rehaut）或外侧滚花表壁。
     *
     * @param inside    true = 凹陷表井内壁（朝向圆心），false = 表壳外侧壁（朝向外部）
     * @param halfAngle 0 = 下半周，180 = 上半周（配合画师顺序前后分层）
     */
    public void drawCylinderWall(GuiGraphics g, ResourceLocation texId,
                                 float radius, float topDepth, float bottomDepth,
                                 float discScale, float discTiltDeg, float halfAngle,
                                 boolean inside, int argb) {
        if (texId == null || (argb >>> 24) < 3 || reducedPerspective) {
            return;
        }
        Plane top = Plane.disc(topDepth, discScale, discTiltDeg);
        Plane bot = Plane.disc(bottomDepth, discScale, discTiltDeg);
        withGlState(g, texId, false, () -> {
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f m = g.pose().last().pose();
            float[] px = new float[4], py = new float[4], pu = new float[4], pv = new float[4];
            float[] pt = new float[2];
            int verts = 0;
            float sign = (halfAngle >= 90.0F) ? -1.0F : 1.0F;
            for (int seg = 0; seg < WALL_SEGMENTS; seg++) {
                for (int i = 0; i < 4; i++) {
                    int[] c = CORNERS[i];
                    int idx = seg + c[0];
                    float wx = CENTER_X + radius * WALL_COS[idx] * sign;
                    float wy = CENTER_Y + radius * WALL_SIN[idx] * sign;
                    project(wx, wy, c[1] == 0 ? top : bot, pt);
                    px[i] = pt[0];
                    py[i] = pt[1];
                    pu[i] = (halfAngle + idx * (180.0F / WALL_SEGMENTS)) / 360.0F;
                    pv[i] = c[1];
                }
                float winding = (px[1] - px[0]) * (py[2] - py[0]) - (py[1] - py[0]) * (px[2] - px[0]);
                if (inside ? winding >= 0.0F : winding <= 0.0F) {
                    continue;
                }
                if (winding > 0.0F) {
                    swap(px, 1, 3);
                    swap(py, 1, 3);
                    swap(pu, 1, 3);
                    swap(pv, 1, 3);
                }
                for (int i = 0; i < 4; i++) {
                    buf.addVertex(m, px[i], py[i], 0.0F).setUv(pu[i], pv[i]).setColor(argb);
                }
                verts += 4;
            }
            if (verts > 0) {
                BufferUploader.drawWithShader(buf.buildOrThrow());
            }
        });
    }

    /** 在指定透视平面上绘制一段抗锯齿发散弧带（用于表盘倒计时、动储弧、双追针瞄准游标弧）。 */
    public void drawProjectedArc(GuiGraphics g, float cx, float cy, float innerR, float outerR,
                                 float startDeg, float sweepDeg, Plane plane, int argb,
                                 int segments, boolean additive) {
        if (outerR <= innerR || Math.abs(sweepDeg) < 0.5F || (argb >>> 24) < 3) {
            return;
        }
        int steps = Math.max(4, Math.round(segments * Math.abs(sweepDeg) / 360.0F));
        float stepRad = (sweepDeg * Mth.DEG_TO_RAD) / steps;
        float startRad = startDeg * Mth.DEG_TO_RAD;
        withColorGlState(g, additive, () -> {
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            Matrix4f m = g.pose().last().pose();
            float[] p0 = new float[2], p1 = new float[2], p2 = new float[2], p3 = new float[2];
            for (int i = 0; i < steps; i++) {
                float a0 = startRad + i * stepRad;
                float a1 = startRad + (i + 1) * stepRad;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                project(cx + c0 * innerR, cy + s0 * innerR, plane, p0);
                project(cx + c0 * outerR, cy + s0 * outerR, plane, p1);
                project(cx + c1 * outerR, cy + s1 * outerR, plane, p2);
                project(cx + c1 * innerR, cy + s1 * innerR, plane, p3);
                buf.addVertex(m, p0[0], p0[1], 0.0F).setColor(argb);
                buf.addVertex(m, p1[0], p1[1], 0.0F).setColor(argb);
                buf.addVertex(m, p2[0], p2[1], 0.0F).setColor(argb);
                buf.addVertex(m, p3[0], p3[1], 0.0F).setColor(argb);
            }
            BufferUploader.drawWithShader(buf.buildOrThrow());
        });
    }

    /** 在透视平面上绘制一段精确线段（用于动储指针、刻度微针、连接引线）。 */
    public void drawProjectedSegment(GuiGraphics g, float x0, float y0, float x1, float y1,
                                     float thickness, Plane plane, int argb, boolean additive) {
        if ((argb >>> 24) < 3) {
            return;
        }
        float[] s0 = new float[2], s1 = new float[2];
        project(x0, y0, plane, s0);
        project(x1, y1, plane, s1);
        float dx = s1[0] - s0[0];
        float dy = s1[1] - s0[1];
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 0.25F) {
            return;
        }
        float half = Math.max(0.6F, thickness * scale * 0.5F);
        float nx = -dy / len * half;
        float ny = dx / len * half;
        withColorGlState(g, additive, () -> {
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            Matrix4f m = g.pose().last().pose();
            buf.addVertex(m, s0[0] - nx, s0[1] - ny, 0.0F).setColor(argb);
            buf.addVertex(m, s0[0] + nx, s0[1] + ny, 0.0F).setColor(argb);
            buf.addVertex(m, s1[0] + nx, s1[1] + ny, 0.0F).setColor(argb);
            buf.addVertex(m, s1[0] - nx, s1[1] - ny, 0.0F).setColor(argb);
            BufferUploader.drawWithShader(buf.buildOrThrow());
        });
    }

    private static void withGlState(GuiGraphics g, ResourceLocation texId, boolean additive, Runnable drawCall) {
        g.flush();
        boolean blend = glIsEnabled(GL_BLEND);
        boolean depth = glIsEnabled(GL_DEPTH_TEST);
        boolean cull = glIsEnabled(GL_CULL_FACE);
        int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
        int srcA = glGetInteger(GL_BLEND_SRC_ALPHA), dstA = glGetInteger(GL_BLEND_DST_ALPHA);
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        if (additive) {
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, texId);
        try {
            drawCall.run();
        } finally {
            GlStateManager._blendFuncSeparate(src, dst, srcA, dstA);
            if (!blend) RenderSystem.disableBlend();
            if (depth) RenderSystem.enableDepthTest();
            if (cull) RenderSystem.enableCull();
        }
    }

    private static void withColorGlState(GuiGraphics g, boolean additive, Runnable drawCall) {
        g.flush();
        boolean blend = glIsEnabled(GL_BLEND);
        boolean depth = glIsEnabled(GL_DEPTH_TEST);
        boolean cull = glIsEnabled(GL_CULL_FACE);
        int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
        int srcA = glGetInteger(GL_BLEND_SRC_ALPHA), dstA = glGetInteger(GL_BLEND_DST_ALPHA);
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        if (additive) {
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        try {
            drawCall.run();
        } finally {
            GlStateManager._blendFuncSeparate(src, dst, srcA, dstA);
            if (!blend) RenderSystem.disableBlend();
            if (depth) RenderSystem.enableDepthTest();
            if (cull) RenderSystem.enableCull();
        }
    }

    private static void swap(float[] arr, int a, int b) {
        float t = arr[a];
        arr[a] = arr[b];
        arr[b] = t;
    }
}
