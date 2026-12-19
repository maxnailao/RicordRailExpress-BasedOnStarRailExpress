package io.wifi.starrailexpress.client.sticker;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.content.sticker.StickerPlacement;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 编辑器的正交相机。投影、点选和绘制都使用这一组变换。 */
public final class StickerView {
    private final Quaternionf rotation = new Quaternionf();
    private StickerMesh mesh;
    private float cx, cy, scale;

    public boolean active() { return mesh != null; }

    public void update(StickerMesh model, int left, int top, int width, boolean back) {
        if (mesh != model) {
            mesh = model;
            rotation.rotationY(back ? (float) Math.PI : 0);
        }
        if (mesh == null) return;
        cx = left + width * 0.5F;
        cy = top + width * 0.5F;
        scale = width * 0.92F / mesh.diameter();
    }

    public void rotate(float yaw, float pitch) {
        rotation.rotateLocalY(yaw).rotateLocalX(pitch).normalize();
    }

    public void apply(PoseStack pose) {
        pose.translate(cx, cy, 150);
        pose.scale(scale, -scale, scale);
        pose.mulPose(rotation);
        Vector3f c = mesh.center();
        pose.translate(0.5F - c.x, 0.5F - c.y, 0.5F - c.z);
    }

    public StickerPlacement pick(double mouseX, double mouseY, StickerPlacement template) {
        Vector3f origin = new Vector3f((float)(mouseX - cx) / scale, (float)(cy - mouseY) / scale, mesh.diameter());
        rotation.transformInverse(origin).add(mesh.center());
        return mesh.pick(origin, rotation.transformInverse(new Vector3f(0, 0, -1)), template);
    }

    public StickerPlacement centerPlacement(StickerPlacement template) {
        StickerPlacement hit = pick(cx, cy, template);
        if (hit != null) return hit;
        // 镂空或弯曲的模型中心可能没有表面。
        for (int r = 1; r <= 8; r++) {
            for (int i = 0; i < 16; i++) {
                double angle = i * Math.PI / 8;
                double radius = scale * mesh.diameter() * r / 18;
                hit = pick(cx + radius * Math.cos(angle), cy + radius * Math.sin(angle), template);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    public Vector3f project(StickerPlacement p, float x, float y) {
        Vector3f v = new Vector3f(x, y, 0).rotateZ((float)Math.toRadians(p.rotation()));
        if (p.surface() == null) {
            // 不改写旧数据。拖动到实际模型表面后才生成空间坐标。
            v.add(mesh.legacyPoint(p, rotation.positiveZ(new Vector3f()).z < 0));
        } else {
            v.rotate(StickerMesh.orientation(p)).add(mesh.point(p));
        }
        v.sub(mesh.center()).rotate(rotation);
        return v.mul(scale, -scale, scale).add(cx, cy, 0);
    }

    public boolean visible(StickerPlacement p) {
        if (p.surface() == null) return Math.abs(rotation.positiveZ(new Vector3f()).z) > 0.001F;
        Vector3f center = project(p, 0, 0);
        Vector3f n = new Vector3f(0, 0, 1).rotate(StickerMesh.orientation(p)).rotate(rotation);
        if (n.z <= 0.001F) return false;
        StickerPlacement front = pick(center.x, center.y, p);
        return front == null || project(front, 0, 0).z - center.z < scale * 0.005F;
    }

    public boolean contains(StickerPlacement p, double mx, double my) {
        if (!visible(p)) return false;
        Vector3f c = project(p, 0, 0);
        Vector3f u = project(p, p.size() / 2, 0).sub(c);
        Vector3f v = project(p, 0, p.size() / 2).sub(c);
        float det = u.x * v.y - u.y * v.x;
        if (Math.abs(det) < 1E-5F) return false;
        double dx = mx - c.x, dy = my - c.y;
        return Math.abs(dx * v.y - dy * v.x) <= Math.abs(det)
                && Math.abs(dy * u.x - dx * u.y) <= Math.abs(det);
    }
}
