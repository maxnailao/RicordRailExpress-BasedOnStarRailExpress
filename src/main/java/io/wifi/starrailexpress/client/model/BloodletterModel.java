package io.wifi.starrailexpress.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.item.KnifeItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockElementRotation;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.EnumMap;

/** 石缝榨血刀沿 X 轴的任意角度不能通过 1.21.1 的 JSON 角度校验，直接构造烘焙元素。 */
public final class BloodletterModel {
    public static final String SKIN = KnifeItem.BLOODLETTER;
    public static final ResourceLocation ID = SRE.id("item/skins/knife/" + SKIN);
    private static final ResourceLocation SOURCE = SRE.id("skins/bloodletter_knife/model.json");
    private static final String TEXTURE = "item/skins/3d/bloodletter_knife";

    private BloodletterModel() {}

    static UnbakedModel load(UnbakedModel fallback) {
        var resources = Minecraft.getInstance().getResourceManager();
        if (resources.getResource(SRE.id("textures/" + TEXTURE + ".png")).isEmpty()) return fallback;
        try (var reader = resources.openAsReader(SOURCE)) {
            var source = JsonParser.parseReader(reader).getAsJsonObject();
            var header = new JsonObject();
            header.add("display", source.get("display"));
            var textures = new JsonObject();
            textures.addProperty("blade", SRE.id(TEXTURE).toString());
            textures.addProperty("particle", "#blade");
            header.add("textures", textures);
            header.add("elements", new JsonArray());
            var model = BlockModel.fromString(header.toString());
            var resolution = source.getAsJsonObject("resolution");
            float u = 16f / resolution.get("width").getAsFloat();
            float v = 16f / resolution.get("height").getAsFloat();
            for (var element : source.getAsJsonArray("elements")) {
                var cube = element.getAsJsonObject();
                var faces = new EnumMap<Direction, BlockElementFace>(Direction.class);
                for (var entry : cube.getAsJsonObject("faces").entrySet()) {
                    var face = entry.getValue().getAsJsonObject();
                    var uv = face.getAsJsonArray("uv");
                    float[] coords = {uv.get(0).getAsFloat() * u, uv.get(1).getAsFloat() * v,
                            uv.get(2).getAsFloat() * u, uv.get(3).getAsFloat() * v};
                    int turn = face.has("rotation") ? face.get("rotation").getAsInt() : 0;
                    faces.put(Direction.byName(entry.getKey()),
                            new BlockElementFace(null, -1, "#blade", new BlockFaceUV(coords, turn)));
                }
                BlockElementRotation rotation = null;
                if (cube.has("rotation")) {
                    Vector3f angles = vector(cube, "rotation");
                    if (angles.y != 0 || angles.z != 0) throw new IllegalArgumentException("Expected X rotation");
                    rotation = new BlockElementRotation(vector(cube, "origin").div(16), Direction.Axis.X, angles.x, false);
                }
                model.getElements().add(new BlockElement(vector(cube, "from"), vector(cube, "to"),
                        faces, rotation, !cube.has("shade") || cube.get("shade").getAsBoolean()));
            }
            return model.getElements().isEmpty() ? fallback : model;
        } catch (IOException | RuntimeException e) {
            SRE.LOGGER.warn("无法加载石缝榨血刀，回退普通刀", e);
            return fallback;
        }
    }

    private static Vector3f vector(JsonObject obj, String key) {
        var v = obj.getAsJsonArray(key);
        return new Vector3f(v.get(0).getAsFloat(), v.get(1).getAsFloat(), v.get(2).getAsFloat());
    }
}
