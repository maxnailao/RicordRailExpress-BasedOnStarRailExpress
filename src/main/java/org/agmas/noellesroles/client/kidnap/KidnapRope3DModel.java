package org.agmas.noellesroles.client.kidnap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 绑匪人质 3D 三圈卡通麻绳模型（对应 {@code models/绳子/kidnap_rope.bbmodel}）：
 * <ul>
 *   <li>上/中/下三道原版 MC 拴绳风格横圈，贴合坐姿反剪手人质的胸腹、双臂与后背交叠手腕；</li>
 *   <li>背后中央方块绳结与两条短绳尾；</li>
 *   <li>全部 32 个方块在类加载时预烘焙到 {@code model.body} 局部空间，渲染时零三角函数、零矩阵压栈、零临时分配。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class KidnapRope3DModel {

    public static final ResourceLocation TEXTURE = Noellesroles.id("textures/entity/kidnap_rope_3d.png");
    private static final float TEX_SIZE = 32.0F;
    private static final float PX = 1.0F / 16.0F;

    private static final UVRect UV_LEAD_A = new UVRect(0, 0, 16, 8);
    private static final UVRect UV_LEAD_B = new UVRect(16, 0, 32, 8);
    private static final UVRect UV_KNOT   = new UVRect(0, 16, 16, 32);
    private static final UVRect UV_TAIL   = new UVRect(16, 16, 32, 28);
    private static final UVRect UV_CAP    = new UVRect(18, 28, 30, 32);

    private static final List<BakedQuad> QUADS_SLIM = new ArrayList<>(192);
    private static final List<BakedQuad> QUADS_WIDE = new ArrayList<>(192);

    static {
        buildAllGeometry(QUADS_SLIM, true);
        buildAllGeometry(QUADS_WIDE, false);
    }

    private KidnapRope3DModel() {
    }

    /**
     * 在已对齐 {@code PlayerModel.body} 的 {@link PoseStack} 空间内提交整套 3D 捆绑绳网格。
     */
    public static void render(PoseStack poseStack, MultiBufferSource buffer, int light) {
        render(poseStack, buffer, light, false);
    }

    /**
     * 按纤细（3px 手臂）或标准（4px 手臂）体型提交贴合的 3D 三圈捆绑绳网格。
     */
    public static void render(PoseStack poseStack, MultiBufferSource buffer, int light, boolean slim) {
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();
        Matrix3f nmat = pose.normal();

        List<BakedQuad> quads = slim ? QUADS_SLIM : QUADS_WIDE;
        Vector3f tmpNorm = new Vector3f();
        for (int i = 0, n = quads.size(); i < n; i++) {
            quads.get(i).emit(mat, nmat, vc, light, tmpNorm);
        }
    }

    private static void buildAllGeometry(List<BakedQuad> out, boolean slim) {
        float w = slim ? 0.0F : 0.90F;
        float zb = slim ? 0.0F : 0.20F;

        // 1) 上圈（y ≈ 20.6）：紧贴上胸与自然垂向身后的上臂（不再大幅外扩）
        float[][] loop1 = {
                {-4.35F,          20.75F, -2.62F},
                { 4.35F,          20.60F, -2.62F},
                { 6.55F + w,      20.55F, -1.05F},
                { 6.65F + w,      20.50F,  2.35F + zb},
                { 4.55F + w * 0.5F, 20.48F,  3.85F + zb},
                { 0.00F,          20.45F,  3.60F + zb},
                {-4.55F - w * 0.5F, 20.52F,  3.85F + zb},
                {-6.65F - w,      20.62F,  2.35F + zb},
                {-6.55F - w,      20.70F, -1.05F},
        };
        addClosedLoop(out, loop1, 1.15F, 1.05F, UV_LEAD_A, 0.34F);

        // 2) 中圈（y ≈ 18.2）：紧贴中腹与微向后收拢的双肘
        float[][] loop2 = {
                {-4.35F,          18.25F, -2.62F},
                { 4.35F,          18.42F, -2.62F},
                { 6.00F + w,      18.36F, -0.05F},
                { 6.10F + w,      18.32F,  3.40F + zb},
                { 4.15F + w * 0.45F, 18.28F,  4.90F + zb},
                { 0.00F,          18.25F,  4.75F + zb},
                {-4.15F - w * 0.45F, 18.30F,  4.90F + zb},
                {-6.10F - w,      18.36F,  3.40F + zb},
                {-6.00F - w,      18.32F, -0.05F},
        };
        addClosedLoop(out, loop2, 1.15F, 1.05F, UV_LEAD_B, 0.34F);

        // 3) 下圈（y ≈ 15.9）：紧贴腰部与背后收拢的小臂/手腕，完全避开坐姿大腿
        float[][] loop3 = {
                {-4.35F,          15.95F, -2.58F},
                { 4.35F,          15.82F, -2.58F},
                { 5.45F + w * 0.9F, 15.86F,  0.85F},
                { 5.55F + w * 0.9F, 15.90F,  4.35F + zb},
                { 3.65F + w * 0.4F, 15.94F,  5.95F + zb},
                { 0.00F,          15.98F,  6.05F + zb},
                {-3.65F - w * 0.4F, 15.94F,  5.95F + zb},
                {-5.55F - w * 0.9F, 15.90F,  4.35F + zb},
                {-5.45F - w * 0.9F, 15.88F,  0.85F},
        };
        addClosedLoop(out, loop3, 1.15F, 1.05F, UV_LEAD_A, 0.34F);

        // 4) 背后卡通方块绳结与两条短绳尾
        float kz = 5.95F + zb;
        addCube(out, -1.35F, 15.05F, kz,        1.35F, 17.05F, kz + 1.55F,  0.0F,   0.0F,   0.0F, UV_KNOT,   false);
        addCube(out,  1.10F, 15.30F, kz + 0.15F, 2.35F, 16.75F, kz + 1.25F,  0.0F, -14.0F, -10.0F, UV_LEAD_B, false);
        addCube(out, -2.35F, 15.30F, kz + 0.15F,-1.10F, 16.75F, kz + 1.25F,  0.0F,  14.0F,  10.0F, UV_LEAD_B, false);
        addCube(out,  0.40F, 13.00F, kz + 0.35F, 1.50F, 15.30F, kz + 1.35F, -8.0F,   0.0F,  16.0F, UV_TAIL,   false);
        addCube(out, -1.50F, 12.75F, kz + 0.35F,-0.40F, 15.30F, kz + 1.35F, -8.0F,   0.0F, -14.0F, UV_TAIL,   false);
    }

    private static void addClosedLoop(List<BakedQuad> out, float[][] pts, float thickH, float thickW, UVRect uv, float overlap) {
        int n = pts.length;
        for (int i = 0; i < n; i++) {
            float[] p1 = pts[i];
            float[] p2 = pts[(i + 1) % n];
            addSegment(out, p1[0], p1[1], p1[2], p2[0], p2[1], p2[2], thickH, thickW, uv, overlap);
        }
    }

    private static void addSegment(List<BakedQuad> out, float x1, float y1, float z1,
                                   float x2, float y2, float z2,
                                   float thickH, float thickW, UVRect uv, float overlap) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4F) {
            return;
        }
        float ext = len + overlap;
        float cx = 0.5F * (x1 + x2);
        float cy = 0.5F * (y1 + y2);
        float cz = 0.5F * (z1 + z2);

        float ux = dx / len;
        float uy = dy / len;
        float uz = dz / len;
        float ryDeg = (float) Math.toDegrees(Math.asin(Math.max(-1.0F, Math.min(1.0F, -uz))));
        float rzDeg = (float) Math.toDegrees(Math.atan2(uy, ux));

        addCube(out,
                cx - ext * 0.5F, cy - thickH * 0.5F, cz - thickW * 0.5F,
                cx + ext * 0.5F, cy + thickH * 0.5F, cz + thickW * 0.5F,
                0.0F, ryDeg, rzDeg, uv, true
        );
    }

    /**
     * 在 Blockbench 坐标系（Y 向上，脚=0，肩/body轴心=24，前=-Z，后=+Z）中按 ZYX 旋转方块，
     * 再无损映射至 Minecraft {@code PlayerModel.body} 局部空间（Y 向下，单位 1/16 方块）。
     */
    private static void addCube(List<BakedQuad> out, float x0, float y0, float z0,
                                float x1, float y1, float z1,
                                float rxDeg, float ryDeg, float rzDeg,
                                UVRect uv, boolean softXCaps) {
        float ox = 0.5F * (x0 + x1);
        float oy = 0.5F * (y0 + y1);
        float oz = 0.5F * (z0 + z1);

        float[][] raw = {
                {x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0},
                {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1},
        };

        double rx = Math.toRadians(rxDeg);
        double ry = Math.toRadians(ryDeg);
        double rz = Math.toRadians(rzDeg);
        double cx = Math.cos(rx), sx = Math.sin(rx);
        double cy = Math.cos(ry), sy = Math.sin(ry);
        double cz = Math.cos(rz), sz = Math.sin(rz);

        float[][] v = new float[8][3];
        for (int i = 0; i < 8; i++) {
            double px = raw[i][0] - ox;
            double py = raw[i][1] - oy;
            double pz = raw[i][2] - oz;
            // Rx
            double yA = cx * py - sx * pz;
            double zA = sx * py + cx * pz;
            // Ry
            double xB =  cy * px + sy * zA;
            double zB = -sy * px + cy * zA;
            // Rz
            double xC = cz * xB - sz * yA;
            double yC = sz * xB + cz * yA;

            float bx = (float) (ox + xC);
            float by = (float) (oy + yC);
            float bz = (float) (oz + zB);

            // Blockbench (Y up, body pivot at y=24) -> Minecraft body space (Y down, pivot at y=0)
            v[i][0] = bx * PX;
            v[i][1] = (24.0F - by) * PX;
            v[i][2] = bz * PX;
        }

        UVRect cap = softXCaps ? UV_CAP : uv;
        addFace(out, v[0], v[1], v[2], v[3], uv);   // north (-Z)
        addFace(out, v[5], v[4], v[7], v[6], uv);   // south (+Z)
        addFace(out, v[4], v[0], v[3], v[7], cap);  // west  (-X)
        addFace(out, v[1], v[5], v[6], v[2], cap);  // east  (+X)
        addFace(out, v[3], v[2], v[6], v[7], uv);   // up    (-Y in MC)
        addFace(out, v[4], v[5], v[1], v[0], uv);   // down  (+Y in MC)
    }

    private static void addFace(List<BakedQuad> out, float[] a, float[] b, float[] c, float[] d, UVRect uv) {
        // Compute outward unit normal in Minecraft space
        float e1x = b[0] - a[0], e1y = b[1] - a[1], e1z = b[2] - a[2];
        float e2x = d[0] - a[0], e2y = d[1] - a[1], e2z = d[2] - a[2];
        float nx = e1y * e2z - e1z * e2y;
        float ny = e1z * e2x - e1x * e2z;
        float nz = e1x * e2y - e1y * e2x;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1e-6F) {
            nx /= len;
            ny /= len;
            nz /= len;
        } else {
            nx = 0.0F;
            ny = -1.0F;
            nz = 0.0F;
        }
        out.add(new BakedQuad(
                a[0], a[1], a[2],
                b[0], b[1], b[2],
                c[0], c[1], c[2],
                d[0], d[1], d[2],
                nx, ny, nz,
                uv.u0 / TEX_SIZE, uv.v0 / TEX_SIZE,
                uv.u1 / TEX_SIZE, uv.v1 / TEX_SIZE
        ));
    }

    private record UVRect(float u0, float v0, float u1, float v1) {
    }

    private record BakedQuad(
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float u0, float v0, float u1, float v1
    ) {
        void emit(Matrix4f mat, Matrix3f nmat, VertexConsumer vc, int light, Vector3f norm) {
            norm.set(nx, ny, nz).mul(nmat).normalize();
            vc.addVertex(mat, x0, y0, z0).setColor(255, 255, 255, 255).setUv(u0, v1)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(norm.x, norm.y, norm.z);
            vc.addVertex(mat, x1, y1, z1).setColor(255, 255, 255, 255).setUv(u1, v1)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(norm.x, norm.y, norm.z);
            vc.addVertex(mat, x2, y2, z2).setColor(255, 255, 255, 255).setUv(u1, v0)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(norm.x, norm.y, norm.z);
            vc.addVertex(mat, x3, y3, z3).setColor(255, 255, 255, 255).setUv(u0, v0)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(norm.x, norm.y, norm.z);
        }
    }
}
