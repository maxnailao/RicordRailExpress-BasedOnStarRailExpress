package org.agmas.noellesroles.client.renderer.penguin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 只读随模组打包的臭企鹅 GLB。模型按网格命名，单位为一个身高，Y 向上、Z 向前。
 * 每个网格一个 primitive，紧排 float 属性、16 位索引，形态键为相对位移。
 */
final class PenguinMesh {
    private static final String PATH = "/assets/noellesroles/models/entity/stinky_penguin.glb";
    private static final Map<String, PenguinMesh> PARTS = readModel();

    final float[] positions;
    final float[] normals;
    final float[] uv;
    final int[] colors;
    final int[] quads;
    private final Map<String, Shape> shapes = new HashMap<>();

    record Shape(float[] positions, float[] normals) {}

    static PenguinMesh part(String name) {
        return Objects.requireNonNull(PARTS.get(name), name);
    }

    Shape shape(String name) {
        return Objects.requireNonNull(shapes.get(name), name);
    }

    private PenguinMesh(Model model, JsonObject mesh) {
        var primitive = mesh.getAsJsonArray("primitives").get(0).getAsJsonObject();
        var attributes = primitive.getAsJsonObject("attributes");
        positions = model.floats(attributes, "POSITION", 3);
        normals = model.floats(attributes, "NORMAL", 3);
        colors = colors(model.floats(attributes, "COLOR_0", 3));
        uv = attributes.has("TEXCOORD_0") ? model.floats(attributes, "TEXCOORD_0", 2) : new float[colors.length * 2];
        quads = model.quads(primitive);
        if (primitive.has("targets")) {
            var targets = primitive.getAsJsonArray("targets");
            var names = mesh.getAsJsonObject("extras").getAsJsonArray("targetNames");
            for (int i = 0; i < targets.size(); i++) {
                var target = targets.get(i).getAsJsonObject();
                shapes.put(names.get(i).getAsString(), new Shape(
                        model.floats(target, "POSITION", 3), model.floats(target, "NORMAL", 3)));
            }
        }
    }

    private static int[] colors(float[] linear) {
        int[] argb = new int[linear.length / 3];
        for (int i = 0; i < linear.length; i++) {
            double x = linear[i];
            double srgb = x < 0.0031308 ? x * 12.92 : 1.055 * Math.pow(x, 1 / 2.4) - 0.055;
            argb[i / 3] |= 0xff000000 | (int) Math.round(srgb * 255) << ((2 - i % 3) * 8);
        }
        return argb;
    }

    private static Map<String, PenguinMesh> readModel() {
        try (InputStream stream = Objects.requireNonNull(PenguinMesh.class.getResourceAsStream(PATH), PATH)) {
            var glb = ByteBuffer.wrap(stream.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            if (glb.getInt() != 0x46546c67 || glb.getInt() != 2 || glb.getInt() != glb.capacity()) {
                throw new IOException("Invalid GLB " + PATH);
            }
            byte[] json = new byte[glb.getInt()];
            if (glb.getInt() != 0x4e4f534a) throw new IOException("Missing GLB JSON");
            glb.get(json);
            var root = JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
            if (glb.getInt() != glb.remaining() - 4 || glb.getInt() != 0x004e4942) throw new IOException("Missing GLB BIN");
            var model = new Model(root, glb.slice().order(ByteOrder.LITTLE_ENDIAN));
            var parts = new HashMap<String, PenguinMesh>();
            for (var element : root.getAsJsonArray("meshes")) {
                var mesh = element.getAsJsonObject();
                parts.put(mesh.get("name").getAsString(), new PenguinMesh(model, mesh));
            }
            return parts;
        } catch (IOException e) {
            throw new IllegalStateException(PATH, e);
        }
    }

    private record Model(JsonObject root, ByteBuffer data) {
        private int seek(JsonObject obj, String key, int componentType) {
            var accessor = root.getAsJsonArray("accessors").get(obj.get(key).getAsInt()).getAsJsonObject();
            var view = root.getAsJsonArray("bufferViews").get(accessor.get("bufferView").getAsInt()).getAsJsonObject();
            if (accessor.get("componentType").getAsInt() != componentType || view.has("byteStride")) {
                throw new IllegalArgumentException("Unexpected GLB layout for " + key);
            }
            data.position(view.get("byteOffset").getAsInt());
            return accessor.get("count").getAsInt();
        }

        float[] floats(JsonObject attr, String name, int size) {
            float[] values = new float[seek(attr, name, 5126) * size];
            data.asFloatBuffer().get(values);
            return values;
        }

        // 导出时四边面拆为 ABC、ACD。还原共边面，独立三角面重复最后一个顶点。
        int[] quads(JsonObject primitive) {
            int count = seek(primitive, "indices", 5123);
            var in = data.asCharBuffer();
            int[] out = new int[count / 3 * 4];
            int j = 0;
            for (int i = 0; i < count; i += 3) {
                int a = in.get(i), b = in.get(i + 1), c = in.get(i + 2);
                out[j++] = a;
                out[j++] = b;
                out[j++] = c;
                if (i + 5 < count && in.get(i + 3) == a && in.get(i + 4) == c) {
                    out[j++] = in.get(i + 5);
                    i += 3;
                } else {
                    out[j++] = c;
                }
            }
            return Arrays.copyOf(out, j);
        }
    }
}
