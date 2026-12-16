package io.wifi.starrailexpress.client.sticker;

import io.wifi.starrailexpress.content.sticker.StickerPlacement;
import net.minecraft.client.renderer.block.model.BakedQuad;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** 只在烘焙时提取模型面。预览与游戏渲染共用同一局部坐标系。 */
public final class StickerMesh {
    private record Face(Vector3f origin, Vector3f u, Vector3f v, Vector3f normal) {}
    private final List<Face> faces = new ArrayList<>();
    private final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
    private final Vector3f span = new Vector3f(Float.NEGATIVE_INFINITY);

    public StickerMesh(List<BakedQuad> quads) {
        for (var quad : quads) {
            int[] data = quad.getVertices();
            int stride = data.length / 4;
            if (stride < 3) continue;
            Vector3f a = vertex(data, 0);
            Vector3f b = vertex(data, stride);
            Vector3f c = vertex(data, 2 * stride);
            Vector3f d = vertex(data, 3 * stride);
            if (!a.isFinite() || !b.isFinite() || !c.isFinite() || !d.isFinite()) continue;
            Vector3f u = new Vector3f(b).sub(a);
            Vector3f v = new Vector3f(d).sub(a);
            Vector3f normal = u.cross(v, new Vector3f());
            if (normal.lengthSquared() < 1E-14F) continue;
            min.min(a).min(b).min(c).min(d);
            span.max(a).max(b).max(c).max(d);
            faces.add(new Face(a, u, v, normal.normalize()));
        }
        span.sub(min).max(new Vector3f(0.0001F));
    }

    private static Vector3f vertex(int[] data, int i) {
        return new Vector3f(Float.intBitsToFloat(data[i]), Float.intBitsToFloat(data[i+1]),
                Float.intBitsToFloat(data[i+2]));
    }

    public boolean usable() { return !faces.isEmpty() && span.isFinite(); }
    public Vector3f center() { return new Vector3f(min).fma(0.5F, span); }
    public float diameter() { return span.length(); }

    /** 旧贴纸的 x/y 是原始模型坐标，渲染时在包围盒的前后各画一次。 */
    public Vector3f legacyPoint(StickerPlacement p, boolean back) {
        return new Vector3f(p.x(), p.y(), back ? min.z : min.z + span.z);
    }

    public Vector3f point(StickerPlacement p) {
        return new Vector3f(p.x(), p.y(), p.surface().z()).mul(span).add(min);
    }

    /** 以面法线为局部 Z 轴，贴纸角度绕该轴旋转。 */
    public static Quaternionf orientation(StickerPlacement p) {
        var s = p.surface();
        Vector3f n = new Vector3f(s.nx(), s.ny(), s.nz()).normalize();
        Vector3f up = Math.abs(n.y) > 0.999F ? new Vector3f(0, 0, -1) : new Vector3f(0, 1, 0);
        return new Quaternionf().lookAlong(n.negate(), up).conjugate();
    }

    /** 正交预览射线，取所有可见矩形面中距离镜头最近的交点。 */
    public StickerPlacement pick(Vector3f origin, Vector3f ray, StickerPlacement template) {
        float nearest = Float.POSITIVE_INFINITY;
        Face hit = null;
        Vector3f delta = new Vector3f();
        for (var face : faces) {
            float facing = ray.dot(face.normal);
            if (facing >= -1E-5F) continue;
            float t = delta.set(face.origin).sub(origin).dot(face.normal) / facing;
            if (t < 0 || t >= nearest) continue;
            delta.set(origin).fma(t, ray).sub(face.origin);
            float u = delta.dot(face.u) / face.u.lengthSquared();
            float v = delta.dot(face.v) / face.v.lengthSquared();
            if (u < -0.0001F || u > 1.0001F || v < -0.0001F || v > 1.0001F) continue;
            nearest = t;
            hit = face;
        }
        if (hit == null) return null;
        Vector3f pos = delta.set(origin).fma(nearest, ray).sub(min).div(span);
        Vector3f n = hit.normal;
        return new StickerPlacement(template.id(), pos.x, pos.y, template.size(), template.rotation(),
                new StickerPlacement.Surface(pos.z, Math.round(n.x * 1000), Math.round(n.y * 1000),
                        Math.round(n.z * 1000))).clamped();
    }
}
