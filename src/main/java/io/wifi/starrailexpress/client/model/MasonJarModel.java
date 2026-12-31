package io.wifi.starrailexpress.client.model;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.math.Transformation;
import io.wifi.starrailexpress.SRE;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockElementRotation;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.Collection;
import java.util.function.Function;

/** 梅森杯的双轴尖刺、斜吸管及反面壳在加载时烘焙，游戏中使用普通静态物品模型。 */
record MasonJarModel(BlockModel header) implements UnbakedModel {
    private static final ResourceLocation BASE = SRE.id("item/skins/grenade/grenade_candy_mason_jar");
    private static final ResourceLocation HAND = BASE.withSuffix("_in_hand");
    private static final ResourceLocation SOURCE = SRE.id("skins/candy_mason_jar/model.json");

    static boolean matches(ResourceLocation id) {
        return BASE.equals(id) || HAND.equals(id);
    }

    @Override
    public Collection<ResourceLocation> getDependencies() {
        return header.getDependencies();
    }

    @Override
    public void resolveParents(Function<ResourceLocation, UnbakedModel> models) {
        header.resolveParents(models);
    }

    @Override
    public BakedModel bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state) {
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(SOURCE)) {
            var data = JsonParser.parseReader(reader).getAsJsonObject();
            var sprite = sprites.apply(header.getMaterial("particle"));
            var result = new SimpleBakedModel.Builder(header, ItemOverrides.EMPTY, true).particle(sprite);
            var bakery = new FaceBakery();
            float scale = 16f / data.getAsJsonObject("resolution").get("width").getAsFloat();
            // 显式零角度可跳过原版对未旋转面的重排，保留负尺寸描边的顶点顺序。
            var identity = new BlockElementRotation(new Vector3f(), Direction.Axis.X, 0, false);
            for (var element : data.getAsJsonArray("elements")) {
                var cube = element.getAsJsonObject();
                var from = vector(cube, "from");
                var to = vector(cube, "to");
                ModelState transform = transform(state, cube);
                for (var entry : cube.getAsJsonObject("faces").entrySet()) {
                    var face = entry.getValue().getAsJsonObject();
                    if (!face.has("texture") || face.get("texture").isJsonNull()) continue;
                    var uv = face.getAsJsonArray("uv");
                    float[] coords = new float[4];
                    for (int i = 0; i < 4; i++) coords[i] = uv.get(i).getAsFloat() * scale;
                    var side = new BlockElementFace(null, -1, "#0", new BlockFaceUV(coords, 0));
                    result.addUnculledFace(bakery.bakeQuad(from, to, side, sprite,
                            Direction.byName(entry.getKey()), transform, identity, true));
                }
            }
            return result.build();
        } catch (IOException | RuntimeException e) {
            SRE.LOGGER.warn("梅森杯模型加载失败，回退普通手雷", e);
            return baker.bake(SRE.id("item/grenade"), state);
        }
    }

    private static ModelState transform(ModelState state, JsonObject cube) {
        if (!cube.has("rotation")) return state;
        // FaceBakery 以方块中心为原点，Blockbench 的旋转中心以模型像素表示。
        Vector3f pivot = vector(cube, "origin").div(16).sub(.5f, .5f, .5f);
        Vector3f angle = vector(cube, "rotation").mul((float) Math.PI / 180);
        var transform = new Transformation(new Matrix4f(state.getRotation().getMatrix())
                .translate(pivot).rotateZYX(angle.z, angle.y, angle.x).translate(pivot.negate()));
        return new ModelState() {
            @Override
            public Transformation getRotation() {
                return transform;
            }
        };
    }

    private static Vector3f vector(JsonObject cube, String key) {
        var values = cube.getAsJsonArray(key);
        return new Vector3f(values.get(0).getAsFloat(), values.get(1).getAsFloat(), values.get(2).getAsFloat());
    }
}
