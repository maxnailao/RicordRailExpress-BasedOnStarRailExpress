package org.agmas.noellesroles.client.handcuffs;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 3D 锻钢手铐分骨骼网格渲染器（对应 {@code models/手铐/handcuffs_3d.bbmodel}）：
 * <ul>
 *   <li>{@link #renderCuff}：单个手腕铐环（八角锻钢双环 + 棘轮下颚 + 黄铜铆钉铰链 + 锁芯盒 + 万向环座），
 *       以手腕中心为原点，手腕沿局部 Y 轴穿过环心，内侧锁芯与万向环座指向 {@code +X}（左铐）或 {@code -X}（右铐）。</li>
 *   <li>{@link #renderDynamicChain}：在左右万向环座的世界/模型空间端点之间动态绘制 3 节 90° 交替互扣的 3D 钢链环，
 *       支持重力垂弧与挣扎拉紧颤动。</li>
 * </ul>
 * 直接按精确面 UV 提交四边面，完全还原 Blockbench 64×64 像素贴图（零面拉伸、零阴影噪点）。
 */
@Environment(EnvType.CLIENT)
public final class Handcuffs3DModel {
    public static final ResourceLocation TEXTURE = Noellesroles.id("textures/entity/handcuffs_3d.png");
    private static final float TEX_SIZE = 64.0F;
    private static final float PX = 1.0F / 16.0F;

    /** 单个铐环从腕心到内侧万向环座挂点的距离（像素）：r_out(2.86) + swivel_eye_center(2.38) = 5.24 px */
    public static final float SWIVEL_ANCHOR_PX = 5.24F;

    private static final UVRect UV_STEEL      = new UVRect(0, 0, 12, 16);
    private static final UVRect UV_STEEL_RIM  = new UVRect(0, 32, 16, 48);
    private static final UVRect UV_INNER      = new UVRect(16, 0, 28, 16);
    private static final UVRect UV_RATCHET    = new UVRect(32, 0, 44, 16);
    private static final UVRect UV_CHAIN_LONG = new UVRect(48, 0, 60, 16);
    private static final UVRect UV_CHAIN_END  = new UVRect(50, 0, 58, 16);
    private static final UVRect UV_LOCK_FACE  = new UVRect(0, 16, 16, 32);
    private static final UVRect UV_LOCK_SIDE  = new UVRect(16, 16, 32, 32);
    private static final UVRect UV_HINGE      = new UVRect(32, 16, 48, 32);
    private static final UVRect UV_SWIVEL     = new UVRect(48, 16, 62, 32);

    private static final List<BoxMesh> LEFT_CUFF_UPPER = new ArrayList<>();
    private static final List<BoxMesh> LEFT_CUFF_JAW = new ArrayList<>();
    private static final List<BoxMesh> RIGHT_CUFF_UPPER = new ArrayList<>();
    private static final List<BoxMesh> RIGHT_CUFF_JAW = new ArrayList<>();
    private static final List<BoxMesh> CHAIN_LINK_HORIZONTAL = new ArrayList<>();
    private static final List<BoxMesh> CHAIN_LINK_VERTICAL = new ArrayList<>();

    static {
        buildCuffGeometry(-1, LEFT_CUFF_UPPER, LEFT_CUFF_JAW);
        buildCuffGeometry(1, RIGHT_CUFF_UPPER, RIGHT_CUFF_JAW);
        buildChainLinkGeometry(CHAIN_LINK_HORIZONTAL, 2.02F, 1.50F, 0.42F, false);
        buildChainLinkGeometry(CHAIN_LINK_VERTICAL, 2.04F, 1.54F, 0.44F, true);
    }

    private Handcuffs3DModel() {}

    /**
     * 渲染单个 3D 锻钢铐环（原点为手腕中心，手腕沿局部 Y 轴穿过环心）。
     *
     * @param leftSide    true = 左腕铐环（锁芯朝 +X，铰链朝 -X）；false = 右腕铐环（锁芯朝 -X，铰链朝 +X）
     * @param jawOpenDeg  下颚棘轮臂张开角度（度）：0 = 完全锁紧；上铐瞬间/解铐瞬间可微张 10°~32°
     */
    public static void renderCuff(PoseStack poseStack, MultiBufferSource buffer, int light,
                                  boolean leftSide, float jawOpenDeg) {
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        List<BoxMesh> upper = leftSide ? LEFT_CUFF_UPPER : RIGHT_CUFF_UPPER;
        List<BoxMesh> jaw = leftSide ? LEFT_CUFF_JAW : RIGHT_CUFF_JAW;

        for (int i = 0, n = upper.size(); i < n; i++) {
            upper.get(i).emit(poseStack, vc, light);
        }

        if (Math.abs(jawOpenDeg) > 0.05F) {
            // 绕外侧铰链销轴（x = outerDir * (2.86 + 0.38) px）旋转下颚棘轮臂，做出真实开合卡扣动画
            float outerDir = leftSide ? -1.0F : 1.0F;
            float pivotX = outerDir * 3.24F * PX;
            poseStack.pushPose();
            poseStack.translate(pivotX, 0.0F, 0.0F);
            poseStack.mulPose(Axis.YP.rotationDegrees(outerDir * jawOpenDeg));
            poseStack.translate(-pivotX, 0.0F, 0.0F);
            for (int i = 0, n = jaw.size(); i < n; i++) {
                jaw.get(i).emit(poseStack, vc, light);
            }
            poseStack.popPose();
        } else {
            for (int i = 0, n = jaw.size(); i < n; i++) {
                jaw.get(i).emit(poseStack, vc, light);
            }
        }
    }

    /**
     * 在当前 PoseStack 空间中的两个万向环座端点（单位：方块）之间动态绘制 3 节（拉长时最多 5 节）
     * 90° 交替互扣的 3D 锻钢链环，并叠加重力垂弧与挣扎拉扯高频颤动。
     *
     * @param p0           左腕万向环挂点（方块单位）
     * @param p1           右腕万向环挂点（方块单位）
     * @param downAxis     当前渲染空间中“重力向下”的单位向量（玩家实体空间为 (0,+1,0)，第一人称相机空间为 (0,-1,0)）
     * @param scale        链条整体缩放（与铐环保持一致）
     * @param struggle     挣扎强度 0..1（越大垂弧越小、颤动越强）
     * @param jitterPhase  连续相位（用于挣扎高频微抖）
     */
    public static void renderDynamicChain(PoseStack poseStack, MultiBufferSource buffer, int light,
                                          Vector3f p0, Vector3f p1, Vector3f downAxis,
                                          float scale, float struggle, float jitterPhase) {
        Vector3f span = new Vector3f(p1).sub(p0);
        float dist = span.length();
        if (dist < 0.008F || !Float.isFinite(dist)) return;

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));

        // 根据双腕间距动态选择 3~5 节奇数链环，保持两端平环扣入万向环座、中间竖环互扣
        float idealStep = 1.45F * PX * scale;
        int linkCount = Math.clamp(Math.round(dist / Math.max(0.01F, idealStep)), 3, 5);
        if ((linkCount & 1) == 0) linkCount++;

        // 垂弧随间距拉紧和挣扎强度衰减：放松时有明显金属重力垂感，挣扎拉扯时瞬间绷直！
        float slack = Math.max(0.0F, (linkCount * idealStep * 1.15F) - dist);
        float sag = Math.min(0.055F * scale, slack * 0.42F) * (1.0F - struggle * 0.82F);
        float vibrateAmp = struggle * 0.0065F * scale;

        Vector3f dir = new Vector3f(span).div(dist);
        Vector3f upHint = new Vector3f(downAxis).negate();
        if (Math.abs(dir.dot(upHint)) > 0.96F) {
            upHint.set(0.0F, 0.0F, 1.0F);
        }
        Vector3f perp = new Vector3f(dir).cross(upHint).normalize();

        // 计算每节链环沿抛物线垂弧的中点与切线朝向
        float linkLengthScale = Math.clamp((dist / (linkCount * 1.38F * PX * scale)), 0.72F, 1.42F);

        for (int i = 0; i < linkCount; i++) {
            float tMid = (i + 0.5F) / linkCount;
            float tA = (float) i / linkCount;
            float tB = (float) (i + 1) / linkCount;

            Vector3f posA = sampleChainPoint(p0, p1, downAxis, perp, tA, sag, vibrateAmp, jitterPhase);
            Vector3f posB = sampleChainPoint(p0, p1, downAxis, perp, tB, sag, vibrateAmp, jitterPhase);
            Vector3f posMid = sampleChainPoint(p0, p1, downAxis, perp, tMid, sag, vibrateAmp, jitterPhase);

            Vector3f tangent = new Vector3f(posB).sub(posA);
            if (tangent.lengthSquared() < 1.0E-8F) tangent.set(dir);
            else tangent.normalize();

            // 构建以 tangent 为 X 轴的正交旋转矩阵
            Vector3f zAxis = new Vector3f(tangent).cross(upHint);
            if (zAxis.lengthSquared() < 1.0E-6F) {
                zAxis.set(perp);
            } else {
                zAxis.normalize();
            }
            Vector3f yAxis = new Vector3f(zAxis).cross(tangent).normalize();

            Matrix3f basis = new Matrix3f();
            basis.setColumn(0, tangent);
            basis.setColumn(1, yAxis);
            basis.setColumn(2, zAxis);
            Quaternionf quat = new Quaternionf().setFromNormalized(basis);

            poseStack.pushPose();
            poseStack.translate(posMid.x, posMid.y, posMid.z);
            poseStack.mulPose(quat);
            // 挣扎时链环绕轴轻微扭转抖动
            if (struggle > 0.01F) {
                float twist = (float) Math.sin(jitterPhase * 1.4F + i * 2.1F) * 14.0F * struggle;
                poseStack.mulPose(Axis.XP.rotationDegrees(twist));
            }
            poseStack.scale(scale * linkLengthScale, scale, scale);

            List<BoxMesh> linkMesh = (i % 2 == 0) ? CHAIN_LINK_HORIZONTAL : CHAIN_LINK_VERTICAL;
            for (int k = 0, m = linkMesh.size(); k < m; k++) {
                linkMesh.get(k).emit(poseStack, vc, light);
            }
            poseStack.popPose();
        }
    }

    private static Vector3f sampleChainPoint(Vector3f p0, Vector3f p1, Vector3f downAxis, Vector3f perp,
                                             float t, float sag, float vibrateAmp, float phase) {
        float arch = 4.0F * t * (1.0F - t);
        float x = p0.x + (p1.x - p0.x) * t + downAxis.x * (sag * arch);
        float y = p0.y + (p1.y - p0.y) * t + downAxis.y * (sag * arch);
        float z = p0.z + (p1.z - p0.z) * t + downAxis.z * (sag * arch);
        if (vibrateAmp > 1.0E-5F) {
            float vib = (float) Math.sin(phase + t * 9.4F) * vibrateAmp * arch;
            float vib2 = (float) Math.cos(phase * 1.37F + t * 6.2F) * vibrateAmp * 0.65F * arch;
            x += perp.x * vib + downAxis.x * vib2;
            y += perp.y * vib + downAxis.y * vib2;
            z += perp.z * vib + downAxis.z * vib2;
        }
        return new Vector3f(x, y, z);
    }

    // ==================== 静态网格构建（精确对应 handcuffs_3d.bbmodel） ====================

    private static void buildCuffGeometry(int sideSign, List<BoxMesh> upper, List<BoxMesh> jaw) {
        float innerDir = -sideSign;
        float outerDir = sideSign;

        float rIn = 2.08F;
        float t = 0.78F;
        float rOut = rIn + t;         // 2.86
        float rMid = rIn + t * 0.5F;  // 2.47
        float sideLen = (float) (2.0 * rOut * Math.tan(Math.PI / 8.0)); // 2.369
        float halfS = sideLen * 0.5F; // 1.185
        float hBow = 0.92F;
        float hJawCore = 0.62F;

        // 1. 北侧固定上弓（-Z）+ 脊线
        upper.add(box(-halfS, -hBow, -rOut, halfS, hBow, -rIn, 0,
                UV_STEEL, UV_STEEL, UV_INNER, UV_STEEL, UV_STEEL_RIM, UV_STEEL_RIM));
        upper.add(box(-halfS * 0.85F, -0.36F, -rOut - 0.16F, halfS * 0.85F, 0.36F, -rOut, 0, UV_STEEL_RIM));

        // 2. 南侧可开合棘轮下颚（+Z）：双钢夹板 + 锯齿核心
        jaw.add(box(-halfS, -hJawCore, rIn, halfS, hJawCore, rOut - 0.10F, 0,
                UV_INNER, UV_RATCHET, UV_RATCHET, UV_RATCHET, UV_STEEL, UV_STEEL));
        jaw.add(box(-halfS, hJawCore, rIn + 0.04F, halfS, hBow, rOut, 0,
                UV_STEEL, UV_STEEL, UV_STEEL, UV_STEEL, UV_STEEL_RIM, UV_INNER));
        jaw.add(box(-halfS, -hBow, rIn + 0.04F, halfS, -hJawCore, rOut, 0,
                UV_STEEL, UV_STEEL, UV_STEEL, UV_STEEL, UV_INNER, UV_STEEL_RIM));

        // 3. 4 段精确 45° 斜角八角弧壁
        float dOff = rMid * 0.70710678F;
        float dLen = sideLen + 0.04F;
        upper.add(rotatedBox(-dOff, 0, -dOff, dLen, (hBow - 0.015F) * 2F, t, 45F,
                UV_STEEL, UV_STEEL, UV_INNER, UV_STEEL, UV_STEEL_RIM, UV_STEEL_RIM));
        upper.add(rotatedBox(dOff, 0, -dOff, dLen, (hBow - 0.015F) * 2F, t, -45F,
                UV_STEEL, UV_STEEL, UV_INNER, UV_STEEL, UV_STEEL_RIM, UV_STEEL_RIM));
        jaw.add(rotatedBox(-dOff, 0, dOff, dLen, (hBow - 0.025F) * 2F, t, -45F,
                UV_INNER, UV_RATCHET, UV_RATCHET, UV_RATCHET, UV_STEEL_RIM, UV_STEEL_RIM));
        jaw.add(rotatedBox(dOff, 0, dOff, dLen, (hBow - 0.025F) * 2F, t, 45F,
                UV_INNER, UV_RATCHET, UV_RATCHET, UV_RATCHET, UV_STEEL_RIM, UV_STEEL_RIM));

        // 4. 外侧铰链关节与黄铜铆钉销轴
        float xo0 = Math.min(outerDir * rIn, outerDir * (rOut + 0.14F));
        float xo1 = Math.max(outerDir * rIn, outerDir * (rOut + 0.14F));
        upper.add(box(xo0, -hBow - 0.04F, -halfS, xo1, hBow + 0.04F, halfS, 0,
                UV_STEEL, outerDir > 0 ? UV_HINGE : UV_INNER, UV_STEEL,
                outerDir < 0 ? UV_HINGE : UV_INNER, UV_STEEL_RIM, UV_STEEL_RIM));
        float kx0 = Math.min(outerDir * (rOut + 0.04F), outerDir * (rOut + 0.72F));
        float kx1 = Math.max(outerDir * (rOut + 0.04F), outerDir * (rOut + 0.72F));
        upper.add(box(kx0, -1.08F, -0.78F, kx1, 1.08F, 0.78F, 0, UV_HINGE));
        float xPin = outerDir * (rOut + 0.38F);
        upper.add(box(xPin - 0.26F, -1.26F, -0.26F, xPin + 0.26F, 1.26F, 0.26F, 0, UV_HINGE));

        // 5. 内侧机械锁芯盒 + 锁孔框 + 铬钢万向环座
        float lx0 = Math.min(innerDir * rIn, innerDir * (rOut + 1.04F));
        float lx1 = Math.max(innerDir * rIn, innerDir * (rOut + 1.04F));
        upper.add(box(lx0, -1.18F, -1.32F, lx1, 1.18F, 1.32F, 0,
                UV_LOCK_FACE, UV_LOCK_SIDE, UV_LOCK_FACE, UV_LOCK_SIDE, UV_LOCK_FACE, UV_LOCK_FACE));
        float nx0 = Math.min(innerDir * (rOut + 0.98F), innerDir * (rOut + 1.34F));
        float nx1 = Math.max(innerDir * (rOut + 0.98F), innerDir * (rOut + 1.34F));
        upper.add(box(nx0, -0.88F, -0.94F, nx1, 0.88F, 0.94F, 0, UV_LOCK_SIDE));

        float lkMidX = (lx0 + lx1) * 0.5F;
        upper.add(box(lkMidX - 0.62F, 1.18F, -0.68F, lkMidX + 0.62F, 1.30F, 0.68F, 0, UV_LOCK_FACE));
        upper.add(box(lkMidX - 0.62F, -0.68F, -1.44F, lkMidX + 0.62F, 0.68F, -1.32F, 0, UV_LOCK_FACE));

        float sx0 = Math.min(innerDir * (rOut + 1.30F), innerDir * (rOut + 1.82F));
        float sx1 = Math.max(innerDir * (rOut + 1.30F), innerDir * (rOut + 1.82F));
        upper.add(box(sx0, -0.50F, -0.50F, sx1, 0.50F, 0.50F, 0, UV_SWIVEL));
        float ex0 = Math.min(innerDir * (rOut + 1.76F), innerDir * (rOut + 2.52F));
        float ex1 = Math.max(innerDir * (rOut + 1.76F), innerDir * (rOut + 2.52F));
        upper.add(box(ex0, 0.36F, -0.28F, ex1, 0.76F, 0.28F, 0, UV_SWIVEL));
        upper.add(box(ex0, -0.76F, -0.28F, ex1, -0.36F, 0.28F, 0, UV_SWIVEL));
        float tx0 = Math.min(innerDir * (rOut + 2.24F), innerDir * (rOut + 2.62F));
        float tx1 = Math.max(innerDir * (rOut + 2.24F), innerDir * (rOut + 2.62F));
        upper.add(box(tx0, -0.72F, -0.28F, tx1, 0.72F, 0.28F, 0, UV_SWIVEL));
    }

    private static void buildChainLinkGeometry(List<BoxMesh> target, float lenX, float widthOuter,
                                               float thick, boolean vertical) {
        float hx = lenX * 0.5F;
        float hw = widthOuter * 0.5F;
        float ht = thick * 0.5F;
        if (vertical) {
            target.add(box(-hx + thick * 0.25F, hw - thick, -ht, hx - thick * 0.25F, hw, ht, 0, UV_CHAIN_LONG));
            target.add(box(-hx + thick * 0.25F, -hw, -ht, hx - thick * 0.25F, -hw + thick, ht, 0, UV_CHAIN_LONG));
            target.add(box(-hx, -hw + thick * 0.2F, -ht, -hx + thick, hw - thick * 0.2F, ht, 0, UV_CHAIN_END));
            target.add(box(hx - thick, -hw + thick * 0.2F, -ht, hx, hw - thick * 0.2F, ht, 0, UV_CHAIN_END));
        } else {
            target.add(box(-hx + thick * 0.25F, -ht, -hw, hx - thick * 0.25F, ht, -hw + thick, 0, UV_CHAIN_LONG));
            target.add(box(-hx + thick * 0.25F, -ht, hw - thick, hx - thick * 0.25F, ht, hw, 0, UV_CHAIN_LONG));
            target.add(box(-hx, -ht, -hw + thick * 0.2F, -hx + thick, ht, hw - thick * 0.2F, 0, UV_CHAIN_END));
            target.add(box(hx - thick, -ht, -hw + thick * 0.2F, hx, ht, hw - thick * 0.2F, 0, UV_CHAIN_END));
        }
    }

    private static BoxMesh box(float x0, float y0, float z0, float x1, float y1, float z1, float rotYDeg, UVRect all) {
        return box(x0, y0, z0, x1, y1, z1, rotYDeg, all, all, all, all, all, all);
    }

    private static BoxMesh box(float x0, float y0, float z0, float x1, float y1, float z1, float rotYDeg,
                               UVRect north, UVRect east, UVRect south, UVRect west, UVRect up, UVRect down) {
        return new BoxMesh(x0 * PX, y0 * PX, z0 * PX, x1 * PX, y1 * PX, z1 * PX,
                (x0 + x1) * 0.5F * PX, (y0 + y1) * 0.5F * PX, (z0 + z1) * 0.5F * PX,
                rotYDeg, north, east, south, west, up, down);
    }

    private static BoxMesh rotatedBox(float cx, float cy, float cz, float w, float h, float d, float rotYDeg,
                                      UVRect north, UVRect east, UVRect south, UVRect west, UVRect up, UVRect down) {
        return new BoxMesh(
                (cx - w * 0.5F) * PX, (cy - h * 0.5F) * PX, (cz - d * 0.5F) * PX,
                (cx + w * 0.5F) * PX, (cy + h * 0.5F) * PX, (cz + d * 0.5F) * PX,
                cx * PX, cy * PX, cz * PX, rotYDeg, north, east, south, west, up, down);
    }

    private record UVRect(float u0, float v0, float u1, float v1) {
        float nu0() { return u0 / TEX_SIZE; }
        float nv0() { return v0 / TEX_SIZE; }
        float nu1() { return u1 / TEX_SIZE; }
        float nv1() { return v1 / TEX_SIZE; }
    }

    private static final class BoxMesh {
        private final float[][] corners = new float[8][3];
        private final float[][] normals = new float[6][3];
        private final UVRect[] uvs;

        // 6 面顶点索引（外向 CCW）：north(-Z), east(+X), south(+Z), west(-X), up(+Y), down(-Y)
        private static final int[][] FACE_VERTS = {
                {1, 0, 3, 2}, // north (-Z)
                {5, 1, 2, 6}, // east  (+X)
                {4, 5, 6, 7}, // south (+Z)
                {0, 4, 7, 3}, // west  (-X)
                {3, 7, 6, 2}, // up    (+Y)
                {0, 1, 5, 4}, // down  (-Y)
        };
        private static final float[][] BASE_NORMALS = {
                {0, 0, -1}, {1, 0, 0}, {0, 0, 1}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}
        };

        BoxMesh(float x0, float y0, float z0, float x1, float y1, float z1,
                float ox, float oy, float oz, float rotYDeg,
                UVRect north, UVRect east, UVRect south, UVRect west, UVRect up, UVRect down) {
            this.uvs = new UVRect[]{north, east, south, west, up, down};
            float[][] raw = {
                    {x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0},
                    {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1},
            };
            float rad = (float) Math.toRadians(rotYDeg);
            float cos = (float) Math.cos(rad);
            float sin = (float) Math.sin(rad);
            for (int i = 0; i < 8; i++) {
                float dx = raw[i][0] - ox;
                float dy = raw[i][1] - oy;
                float dz = raw[i][2] - oz;
                corners[i][0] = dx * cos + dz * sin + ox;
                corners[i][1] = dy + oy;
                corners[i][2] = -dx * sin + dz * cos + oz;
            }
            for (int f = 0; f < 6; f++) {
                float nx = BASE_NORMALS[f][0];
                float ny = BASE_NORMALS[f][1];
                float nz = BASE_NORMALS[f][2];
                normals[f][0] = nx * cos + nz * sin;
                normals[f][1] = ny;
                normals[f][2] = -nx * sin + nz * cos;
            }
        }

        void emit(PoseStack poseStack, VertexConsumer vc, int light) {
            PoseStack.Pose pose = poseStack.last();
            Matrix4f mat = pose.pose();
            for (int f = 0; f < 6; f++) {
                UVRect uv = uvs[f];
                int[] idx = FACE_VERTS[f];
                float nx = normals[f][0], ny = normals[f][1], nz = normals[f][2];
                float u0 = uv.nu0(), v0 = uv.nv0(), u1 = uv.nu1(), v1 = uv.nv1();
                emitVertex(vc, mat, pose, corners[idx[0]], u0, v1, light, nx, ny, nz);
                emitVertex(vc, mat, pose, corners[idx[1]], u1, v1, light, nx, ny, nz);
                emitVertex(vc, mat, pose, corners[idx[2]], u1, v0, light, nx, ny, nz);
                emitVertex(vc, mat, pose, corners[idx[3]], u0, v0, light, nx, ny, nz);
            }
        }

        private static void emitVertex(VertexConsumer vc, Matrix4f mat, PoseStack.Pose pose,
                                       float[] p, float u, float v, int light,
                                       float nx, float ny, float nz) {
            vc.addVertex(mat, p[0], p[1], p[2])
                    .setColor(255, 255, 255, 255)
                    .setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light)
                    .setNormal(pose, nx, ny, nz);
        }
    }
}
