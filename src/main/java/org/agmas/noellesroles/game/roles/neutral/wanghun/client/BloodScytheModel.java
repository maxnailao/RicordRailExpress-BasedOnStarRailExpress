package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.server.packs.resources.ResourceManager;
import org.agmas.noellesroles.Noellesroles;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 读取原始三角网格和确认过的动作采样，沿用实体渲染的深度、法线和光照。 */
public final class BloodScytheModel {
    public record Frame(Matrix4f first, Matrix4f third, float left) {}
    private record Face(Vector3f a, Vector3f b, Vector3f c, Vector3f normal, int color) {}
    private static List<Face> faces = List.of();
    private static Map<String, Frame[]> tracks = Map.of();
    private static Frame idle = new Frame(new Matrix4f(), new Matrix4f(), 1);
    private static final RenderType LAYER = RenderType.entityCutoutNoCull(Noellesroles.id("textures/misc/wanghun_white.png"));

    private BloodScytheModel() {}

    private static JsonObject read(ResourceManager manager, String path) throws IOException {
        try (var reader = manager.getResourceOrThrow(Noellesroles.id(path)).openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    public static void reload(ResourceManager manager) {
        try {
            var model = read(manager, "models/wanghun/blood_scythe_mesh.json");
            var palette = model.getAsJsonArray("palette");
            var loaded = new ArrayList<Face>();
            for (var entry : model.getAsJsonArray("parts")) {
                var part = entry.getAsJsonObject();
                var vertices = part.getAsJsonArray("vertices");
                var color = palette.get(part.get("material").getAsInt()).getAsJsonArray();
                int rgb = 0xFF000000 | (Math.round(color.get(0).getAsFloat() * 255) << 16)
                        | (Math.round(color.get(1).getAsFloat() * 255) << 8) | Math.round(color.get(2).getAsFloat() * 255);
                for (var indices : part.getAsJsonArray("triangles")) {
                    var triangle = indices.getAsJsonArray();
                    Vector3f a = vector(vertices.get(triangle.get(0).getAsInt()).getAsJsonArray());
                    Vector3f b = vector(vertices.get(triangle.get(1).getAsInt()).getAsJsonArray());
                    Vector3f c = vector(vertices.get(triangle.get(2).getAsInt()).getAsJsonArray());
                    Vector3f normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
                    if (normal.lengthSquared() < 1e-12F) continue;
                    loaded.add(new Face(a, b, c, normal.normalize(), rgb));
                }
            }
            var animation = read(manager, "animations/wanghun/blood_scythe.json");
            var loadedTracks = new HashMap<String, Frame[]>();
            for (var entry : animation.getAsJsonObject("tracks").entrySet()) {
                var values = entry.getValue().getAsJsonArray();
                Frame[] frames = new Frame[values.size()];
                for (int i = 0; i < frames.length; i++) frames[i] = frame(values.get(i).getAsJsonObject());
                loadedTracks.put(entry.getKey(), frames);
            }
            faces = List.copyOf(loaded);
            tracks = Map.copyOf(loadedTracks);
            idle = frame(animation.getAsJsonObject("idle"));
        } catch (IOException | RuntimeException error) {
            faces = List.of();
            tracks = Map.of();
            Noellesroles.LOGGER.error("嗜血镰刃资源加载失败", error);
        }
    }

    private static Vector3f vector(JsonArray a) {
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    private static Matrix4f matrix(JsonArray a) {
        float[] values = new float[16];
        for (int i = 0; i < 16; i++) values[i] = a.get(i).getAsFloat();
        return new Matrix4f().set(values);
    }

    private static Frame frame(JsonObject value) {
        return new Frame(matrix(value.getAsJsonArray("fp")), matrix(value.getAsJsonArray("third")), value.get("left").getAsFloat());
    }

    public static Frame idle() { return idle; }

    public static Frame sample(String track, float seconds) {
        var frames = tracks.get(track);
        if (frames == null || frames.length == 0) return idle;
        float position = Math.clamp(seconds * 120, 0, frames.length - 1);
        int i = (int) position, j = Math.min(i + 1, frames.length - 1);
        float t = position - i;
        return new Frame(new Matrix4f(frames[i].first).lerp(frames[j].first, t),
                new Matrix4f(frames[i].third).lerp(frames[j].third, t), frames[i].left + (frames[j].left - frames[i].left) * t);
    }

    /** 任意蓄力时刻取消时，从当时完整姿态平滑回转，避免跳到头顶再回位。 */
    public static Frame cancel(int chargeTicks, float seconds) {
        Frame start = sample("charge", chargeTicks / 20F);
        float u = Math.clamp(seconds / 1.05F, 0, 1), eased = u * u * (3 - 2 * u);
        return new Frame(returning(start.first, idle.first, eased), returning(start.third, idle.third, eased),
                1 - (float) Math.sin(Math.PI * u));
    }

    private static Matrix4f returning(Matrix4f from, Matrix4f to, float t) {
        var p = from.getTranslation(new Vector3f()).lerp(to.getTranslation(new Vector3f()), t);
        var q = from.getUnnormalizedRotation(new Quaternionf()).nlerp(to.getUnnormalizedRotation(new Quaternionf()), t);
        var s = from.getScale(new Vector3f()).lerp(to.getScale(new Vector3f()), t);
        return new Matrix4f().translationRotateScale(p, q, s).translate(0, .42F, 0)
                .rotateZ((float) (Math.PI * 2 * t)).translate(0, -.42F, 0);
    }

    public static void render(PoseStack poses, MultiBufferSource buffers, int light) {
        var consumer = buffers.getBuffer(LAYER);
        var pose = poses.last();
        for (var face : faces) {
            vertex(consumer, pose, face.a, face, light);
            vertex(consumer, pose, face.b, face, light);
            vertex(consumer, pose, face.c, face, light);
            // 实体管线使用四边形，最后一个顶点重复以表达同一三角形。
            vertex(consumer, pose, face.c, face, light);
        }
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, Vector3f point, Face face, int light) {
        consumer.addVertex(pose.pose(), point.x, point.y, point.z).setColor(face.color).setUv(.5F, .5F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, face.normal.x, face.normal.y, face.normal.z);
    }
}
