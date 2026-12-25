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
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import static org.lwjgl.opengl.GL32C.*;

/**
 * <b>午夜天文深井巨轮 · 纯 2D 多景深 2.5D 透视投影与 64 段圆柱内壁渲染引擎</b>。
 *
 * <p>
 * 完全基于纯 2D 数学顶点投影（不引入任何 3D 模型或实体舞台），在 {@code 1920×1080} 逻辑画布上
 * 驱动 6 层景深平面（井底 {@code -152} → 深井齿轮 {@code -108} → 复杂子盘 {@code -58} → 弧桥陀飞轮 {@code -16}
 * → 表圈指针 {@code +18} → 左右弧翼 {@code +48..+72}），并无缝渲染 64 段透视圆柱黄铜内影壁与表壳侧壁。
 * 支持 {@link #beginPass(GuiGraphics)} / {@link #endPass()} 单次 GL 状态批处理与零堆分配热路径，
 * 在光影（Iris + Sodium）与 ModernUI 环境下消除每帧数百次 {@code glGet*} 管线阻塞并保证深度隔离安全。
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
    private static final int WALL_SEGMENTS = 64;
    private static final int[][] CORNERS = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
    private static final float[] WALL_COS = new float[WALL_SEGMENTS + 1];
    private static final float[] WALL_SIN = new float[WALL_SEGMENTS + 1];

    private static final int SHADER_NONE = 0;
    private static final int SHADER_TEX_COLOR = 1;
    private static final int SHADER_COLOR = 2;

    static {
        for (int i = 0; i <= WALL_SEGMENTS; i++) {
            double rad = Math.toRadians(i * 180.0 / WALL_SEGMENTS);
            WALL_COS[i] = (float) Math.cos(rad);
            WALL_SIN[i] = (float) Math.sin(rad);
        }
    }

    /** 可复用的 2.5D 透视平面参数（零每帧对象分配）。 */
    public static final class Plane {
        private float depth;
        private float scale = 1.0F;
        private float tiltDeg;
        private float offsetX;
        private float offsetY;
        private boolean compensateDepth = true;

        public Plane() {
        }

        public Plane(float depth, float scale, float tiltDeg, float offsetX, float offsetY, boolean compensateDepth) {
            set(depth, scale, tiltDeg, offsetX, offsetY, compensateDepth);
        }

        public Plane set(float depth, float scale, float tiltDeg, float offsetX, float offsetY, boolean compensateDepth) {
            this.depth = depth;
            this.scale = scale;
            this.tiltDeg = tiltDeg;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.compensateDepth = compensateDepth;
            return this;
        }

        public Plane setAt(float depth) {
            return set(depth, 1.0F, 0.0F, 0.0F, 0.0F, true);
        }

        public Plane setDisc(float depth, float scale, float tiltDeg) {
            return set(depth, scale, tiltDeg, 0.0F, 0.0F, false);
        }

        public static Plane at(float depth) {
            return new Plane(depth, 1.0F, 0.0F, 0.0F, 0.0F, true);
        }

        public static Plane disc(float depth, float scale, float tiltDeg) {
            return new Plane(depth, scale, tiltDeg, 0.0F, 0.0F, false);
        }

        public float depth() {
            return depth;
        }

        public float scale() {
            return scale;
        }

        public float tiltDeg() {
            return tiltDeg;
        }

        public float offsetX() {
            return offsetX;
        }

        public float offsetY() {
            return offsetY;
        }

        public boolean compensateDepth() {
            return compensateDepth;
        }
    }

    private float scale = 1.0F;
    private float offsetX;
    private float offsetY;
    private boolean reducedPerspective;

    private double sinYaw;
    private double cosYaw = 1.0;
    private double sinPitch;
    private double cosPitch = 1.0;
    private double sinRoll;
    private double cosRoll = 1.0;

    private float cachedTilt = Float.NaN;
    private double sinTilt;
    private double cosTilt = 1.0;

    // 渲染线程复用缓冲，彻底杜绝热路径数组与对象分配
    private final float[] tmp = new float[2];
    private final float[] p0 = new float[2];
    private final float[] p1 = new float[2];
    private final float[] p2 = new float[2];
    private final float[] p3 = new float[2];
    private final float[] wallPx = new float[4];
    private final float[] wallPy = new float[4];
    private final float[] wallPu = new float[4];
    private final float[] wallPv = new float[4];
    private final Plane wallTopPlane = new Plane();
    private final Plane wallBotPlane = new Plane();

    // 单次 GL 状态批处理上下文
    private boolean inPass;
    private boolean savedBlend;
    private boolean savedDepth;
    private boolean savedCull;
    private int savedSrc;
    private int savedDst;
    private int savedSrcA;
    private int savedDstA;
    private boolean passAdditive;
    private int passShaderMode = SHADER_NONE;
    @Nullable
    private ResourceLocation passTexId;

    public HorologiumProjection() {
    }

    public HorologiumProjection(int screenW, int screenH, float yawDeg, float pitchDeg, boolean reducedMotion) {
        configure(screenW, screenH, yawDeg, pitchDeg, reducedMotion);
    }

    /** 每帧复用更新当前屏幕尺寸与相机视角，不产生堆分配。 */
    public void configure(int screenW, int screenH, float yawDeg, float pitchDeg, boolean reducedMotion) {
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
        this.cachedTilt = Float.NaN;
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

    /**
     * 开启一次批量透视渲染通道：仅刷新一次 {@code GuiGraphics} 缓冲并保存一次 GL 状态，
     * 通道内所有透视绘制直接复用已设置的混合/深度/剔除状态，大幅消除光影管线下的 {@code glGet*} 同步卡顿。
     */
    public void beginPass(GuiGraphics g) {
        if (inPass) {
            return;
        }
        g.flush();
        savedBlend = glIsEnabled(GL_BLEND);
        savedDepth = glIsEnabled(GL_DEPTH_TEST);
        savedCull = glIsEnabled(GL_CULL_FACE);
        savedSrc = glGetInteger(GL_BLEND_SRC_RGB);
        savedDst = glGetInteger(GL_BLEND_DST_RGB);
        savedSrcA = glGetInteger(GL_BLEND_SRC_ALPHA);
        savedDstA = glGetInteger(GL_BLEND_DST_ALPHA);

        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.defaultBlendFunc();

        inPass = true;
        passAdditive = false;
        passShaderMode = SHADER_NONE;
        passTexId = null;
    }

    /** 结束批量透视渲染通道并恢复 GL 状态。 */
    public void endPass() {
        if (!inPass) {
            return;
        }
        inPass = false;
        passShaderMode = SHADER_NONE;
        passTexId = null;
        GlStateManager._blendFuncSeparate(savedSrc, savedDst, savedSrcA, savedDstA);
        if (!savedBlend) RenderSystem.disableBlend();
        if (savedDepth) RenderSystem.enableDepthTest();
        if (savedCull) RenderSystem.enableCull();
    }

    private void applyBlendMode(boolean additive) {
        if (passAdditive == additive) {
            return;
        }
        passAdditive = additive;
        if (additive) {
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        } else {
            RenderSystem.defaultBlendFunc();
        }
    }

    private void prepareTexState(ResourceLocation texId, boolean additive) {
        applyBlendMode(additive);
        if (passShaderMode != SHADER_TEX_COLOR) {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            passShaderMode = SHADER_TEX_COLOR;
        }
        if (passTexId != texId && !texId.equals(passTexId)) {
            RenderSystem.setShaderTexture(0, texId);
            passTexId = texId;
        }
    }

    private void prepareColorState(boolean additive) {
        applyBlendMode(additive);
        if (passShaderMode != SHADER_COLOR) {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            passShaderMode = SHADER_COLOR;
        }
    }

    /** 将 1920×1080 逻辑平面坐标投影至屏幕坐标。 */
    public void project(float x, float y, Plane plane, float[] out) {
        if (reducedPerspective) {
            float sx = CENTER_X + (x - CENTER_X) * plane.scale + plane.offsetX;
            float sy = CENTER_Y + (y - CENTER_Y) * plane.scale + plane.offsetY;
            out[0] = offsetX + sx * scale;
            out[1] = offsetY + sy * scale;
            return;
        }
        float compensation = plane.compensateDepth ? (1.0F - plane.depth / 1760.0F) : 1.0F;
        double px = (x - CENTER_X) * plane.scale * compensation;
        double py = (y - CENTER_Y) * plane.scale * compensation;
        double depth = plane.depth * (plane.compensateDepth ? 1.0 : plane.scale);
        updateTilt(plane.tiltDeg);
        double pz = depth * cosTilt + sinTilt * py;
        py = py * cosTilt - depth * sinTilt;
        double x1 = cosYaw * px + sinYaw * pz;
        double z1 = -sinYaw * px + cosYaw * pz;
        double y1 = cosPitch * py - sinPitch * z1;
        double z2 = sinPitch * py + cosPitch * z1;
        double persp = DISTANCE / Math.max(120.0, DISTANCE - z2);
        float rx = (float) ((x1 * cosRoll - y1 * sinRoll) * persp);
        float ry = (float) ((x1 * sinRoll + y1 * cosRoll) * persp);
        out[0] = offsetX + (CENTER_X + rx + plane.offsetX) * scale;
        out[1] = offsetY + (CENTER_Y + ry + plane.offsetY) * scale;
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
        if (tiltDeg == 0.0F) {
            sinTilt = 0.0;
            cosTilt = 1.0;
        } else {
            double rad = Math.toRadians(tiltDeg);
            sinTilt = Math.sin(rad);
            cosTilt = Math.cos(rad);
        }
    }

    /** 检测屏幕坐标是否落在给定透视矩形内（零堆分配）。 */
    public boolean containsBox(float x0, float y0, float w, float h, Plane plane, double mx, double my) {
        project(x0, y0, plane, p0);
        project(x0 + w, y0, plane, p1);
        project(x0 + w, y0 + h, plane, p2);
        project(x0, y0 + h, plane, p3);
        return pointInQuad(mx, my, p0, p1, p2, p3);
    }

    /** 检测屏幕坐标是否落在给定透视圆形内（零堆分配，含倾斜椭圆精度）。 */
    public boolean containsCircle(float cx, float cy, float r, Plane plane, double mx, double my) {
        int segs = 20;
        boolean pos = false, neg = false;
        project(cx + r, cy, plane, p0);
        for (int i = 1; i <= segs; i++) {
            double ang = (i * Math.PI * 2.0) / segs;
            project(cx + (float) Math.cos(ang) * r, cy + (float) Math.sin(ang) * r, plane, p1);
            double cross = (p1[0] - p0[0]) * (my - p0[1]) - (p1[1] - p0[1]) * (mx - p0[0]);
            pos |= cross > 0;
            neg |= cross < 0;
            if (pos && neg) {
                return false;
            }
            p0[0] = p1[0];
            p0[1] = p1[1];
        }
        return true;
    }

    private static boolean pointInQuad(double mx, double my, float[] a, float[] b, float[] c, float[] d) {
        double c0 = (b[0] - a[0]) * (my - a[1]) - (b[1] - a[1]) * (mx - a[0]);
        double c1 = (c[0] - b[0]) * (my - b[1]) - (c[1] - b[1]) * (mx - b[0]);
        double c2 = (d[0] - c[0]) * (my - c[1]) - (d[1] - c[1]) * (mx - c[0]);
        double c3 = (a[0] - d[0]) * (my - d[1]) - (a[1] - d[1]) * (mx - d[0]);
        boolean pos = (c0 > 0) || (c1 > 0) || (c2 > 0) || (c3 > 0);
        boolean neg = (c0 < 0) || (c1 < 0) || (c2 < 0) || (c3 < 0);
        return !(pos && neg);
    }

    // ══════════════════════════════════════════════════════════════════
    // 透视纹理网格 & 64 段圆柱内/外壁渲染（ModernUI 深度隔离安全）
    // ══════════════════════════════════════════════════════════════════

    public void drawBox(GuiGraphics g, @Nullable ResourceLocation texId, float x0, float y0, float w, float h,
                        Plane plane, int argb, int subdivisions, boolean additive) {
        drawBoxUv(g, texId, x0, y0, w, h, 0.0F, 0.0F, 1.0F, 1.0F, plane, argb, subdivisions, additive);
    }

    public void drawBoxUv(GuiGraphics g, @Nullable ResourceLocation texId, float x0, float y0, float w, float h,
                          float u0, float v0, float u1, float v1,
                          Plane plane, int argb, int subdivisions, boolean additive) {
        if (texId == null || w <= 0.5F || h <= 0.5F || (argb >>> 24) < 3) {
            return;
        }
        int subs = reducedPerspective ? 1 : Math.max(1, subdivisions);
        boolean ownPass = !inPass;
        if (ownPass) beginPass(g);
        try {
            prepareTexState(texId, additive);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f m = g.pose().last().pose();
            for (int iy = 0; iy < subs; iy++) {
                for (int ix = 0; ix < subs; ix++) {
                    for (int[] c : CORNERS) {
                        float fx = (ix + c[0]) / (float) subs;
                        float fy = (iy + c[1]) / (float) subs;
                        project(x0 + fx * w, y0 + fy * h, plane, tmp);
                        buf.addVertex(m, tmp[0], tmp[1], 0.0F)
                                .setUv(Mth.lerp(fx, u0, u1), Mth.lerp(fy, v0, v1))
                                .setColor(argb);
                    }
                }
            }
            BufferUploader.drawWithShader(buf.buildOrThrow());
        } finally {
            if (ownPass) endPass();
        }
    }

    /** 在指定 2.5D 透视平面上绕中心点旋转并绘制细分无畸变纹理（用于深井齿轮、指针、陀飞轮、月相盘）。 */
    public void drawRotated(GuiGraphics g, @Nullable ResourceLocation texId, float cx, float cy, float w, float h,
                            float degrees, Plane plane, int argb, int subdivisions, boolean additive) {
        drawRotatedUv(g, texId, cx, cy, w, h, 0.0F, 0.0F, 1.0F, 1.0F, degrees, plane, argb, subdivisions, additive);
    }

    /** 在指定 2.5D 透视平面上绕中心点旋转并绘制自定义 UV 区域的细分无畸变纹理（用于图集精灵、职业旗帜）。 */
    public void drawRotatedUv(GuiGraphics g, @Nullable ResourceLocation texId, float cx, float cy, float w, float h,
                              float u0, float v0, float u1, float v1,
                              float degrees, Plane plane, int argb, int subdivisions, boolean additive) {
        if (texId == null || w <= 0.5F || h <= 0.5F || (argb >>> 24) < 3) {
            return;
        }
        int subs = reducedPerspective ? 1 : Math.max(1, subdivisions);
        float rad = degrees * Mth.DEG_TO_RAD;
        float cos = Mth.cos(rad);
        float sin = Mth.sin(rad);
        boolean ownPass = !inPass;
        if (ownPass) beginPass(g);
        try {
            prepareTexState(texId, additive);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f m = g.pose().last().pose();
            for (int iy = 0; iy < subs; iy++) {
                for (int ix = 0; ix < subs; ix++) {
                    for (int[] c : CORNERS) {
                        float fx = (ix + c[0]) / (float) subs;
                        float fy = (iy + c[1]) / (float) subs;
                        float lx = (fx - 0.5F) * w;
                        float ly = (fy - 0.5F) * h;
                        float wx = cx + lx * cos - ly * sin;
                        float wy = cy + lx * sin + ly * cos;
                        project(wx, wy, plane, tmp);
                        buf.addVertex(m, tmp[0], tmp[1], 0.0F)
                                .setUv(Mth.lerp(fx, u0, u1), Mth.lerp(fy, v0, v1))
                                .setColor(argb);
                    }
                }
            }
            BufferUploader.drawWithShader(buf.buildOrThrow());
        } finally {
            if (ownPass) endPass();
        }
    }

    /**
     * 渲染 64 段真实透视圆柱表壳内影壁（Rehaut）或外侧滚花表壁。
     *
     * @param inside    true = 凹陷表井内壁（朝向圆心），false = 表壳外侧壁（朝向外部）
     * @param halfAngle 0 = 下半周，180 = 上半周（配合画师顺序前后分层）
     */
    public void drawCylinderWall(GuiGraphics g, @Nullable ResourceLocation texId,
                                 float radius, float topDepth, float bottomDepth,
                                 float discScale, float discTiltDeg, float halfAngle,
                                 boolean inside, int argb) {
        if (texId == null || (argb >>> 24) < 3 || reducedPerspective) {
            return;
        }
        wallTopPlane.setDisc(topDepth, discScale, discTiltDeg);
        wallBotPlane.setDisc(bottomDepth, discScale, discTiltDeg);
        boolean ownPass = !inPass;
        if (ownPass) beginPass(g);
        try {
            prepareTexState(texId, false);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f m = g.pose().last().pose();
            int verts = 0;
            float sign = (halfAngle >= 90.0F) ? -1.0F : 1.0F;
            float segDeg = 180.0F / WALL_SEGMENTS;
            for (int seg = 0; seg < WALL_SEGMENTS; seg++) {
                for (int i = 0; i < 4; i++) {
                    int[] c = CORNERS[i];
                    int idx = seg + c[0];
                    float wx = CENTER_X + radius * WALL_COS[idx] * sign;
                    float wy = CENTER_Y + radius * WALL_SIN[idx] * sign;
                    project(wx, wy, c[1] == 0 ? wallTopPlane : wallBotPlane, tmp);
                    wallPx[i] = tmp[0];
                    wallPy[i] = tmp[1];
                    wallPu[i] = (halfAngle + idx * segDeg) / 360.0F;
                    wallPv[i] = c[1];
                }
                float winding = (wallPx[1] - wallPx[0]) * (wallPy[2] - wallPy[0])
                        - (wallPy[1] - wallPy[0]) * (wallPx[2] - wallPx[0]);
                if (inside ? winding >= 0.0F : winding <= 0.0F) {
                    continue;
                }
                if (winding > 0.0F) {
                    swap(wallPx, 1, 3);
                    swap(wallPy, 1, 3);
                    swap(wallPu, 1, 3);
                    swap(wallPv, 1, 3);
                }
                for (int i = 0; i < 4; i++) {
                    buf.addVertex(m, wallPx[i], wallPy[i], 0.0F).setUv(wallPu[i], wallPv[i]).setColor(argb);
                }
                verts += 4;
            }
            if (verts > 0) {
                BufferUploader.drawWithShader(buf.buildOrThrow());
            }
        } finally {
            if (ownPass) endPass();
        }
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
        boolean ownPass = !inPass;
        if (ownPass) beginPass(g);
        try {
            prepareColorState(additive);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            Matrix4f m = g.pose().last().pose();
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
        } finally {
            if (ownPass) endPass();
        }
    }

    /** 在透视平面上绘制一段精确线段（用于动储指针、刻度微针、连接引线、悬停鎏金高光边）。 */
    public void drawProjectedSegment(GuiGraphics g, float x0, float y0, float x1, float y1,
                                     float thickness, Plane plane, int argb, boolean additive) {
        if ((argb >>> 24) < 3) {
            return;
        }
        project(x0, y0, plane, p0);
        project(x1, y1, plane, p1);
        float dx = p1[0] - p0[0];
        float dy = p1[1] - p0[1];
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 0.25F) {
            return;
        }
        float half = Math.max(0.6F, thickness * scale * 0.5F);
        float nx = -dy / len * half;
        float ny = dx / len * half;
        boolean ownPass = !inPass;
        if (ownPass) beginPass(g);
        try {
            prepareColorState(additive);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            Matrix4f m = g.pose().last().pose();
            buf.addVertex(m, p0[0] - nx, p0[1] - ny, 0.0F).setColor(argb);
            buf.addVertex(m, p0[0] + nx, p0[1] + ny, 0.0F).setColor(argb);
            buf.addVertex(m, p1[0] + nx, p1[1] + ny, 0.0F).setColor(argb);
            buf.addVertex(m, p1[0] - nx, p1[1] - ny, 0.0F).setColor(argb);
            BufferUploader.drawWithShader(buf.buildOrThrow());
        } finally {
            if (ownPass) endPass();
        }
    }

    private static void swap(float[] arr, int a, int b) {
        float t = arr[a];
        arr[a] = arr[b];
        arr[b] = t;
    }
}
