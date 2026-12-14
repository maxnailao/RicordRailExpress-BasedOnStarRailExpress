package io.wifi.starrailexpress.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 血狱棘骸第一人称完整渲染 + 骨骼 idle 动画。
 *
 * <p>模型在转换阶段被拆成：
 * <ul>
 *     <li>静态完整（含握把） / 静态覆盖层（无握把）；</li>
 *     <li>每根动画骨骼一个独立模型（4 个翅膀 rotation + 4 个骨棱 position）。</li>
 * </ul>
 * 渲染时每个骨骼模型在 display 变换之后叠加骨骼动画，再按三层顺序绘制：
 * 完整枪模（写深度）→ 手模（NO_DEPTH）→ 覆盖层（LEQUAL，画在手后）。
 *
 * <p>动画元数据由 tools/convert_bbmodel_gun.js 写到
 * {@code assets/starrailexpress/skins/xueyujihai/idle_animation.json}。
 */
@Environment(EnvType.CLIENT)
public final class XueyujihaiGunOverlayRenderer {

    private static final ResourceLocation FULL_STATIC_ID = SRE.id(
            "item/skins/revolver/revolver_xueyujihai_full_static");
    private static final ResourceLocation OVERLAY_STATIC_ID = SRE.id(
            "item/skins/revolver/revolver_xueyujihai_overlay_static");
    /** 旧的整体模型：素材包没有拆分文件时退回静态渲染。 */
    private static final ResourceLocation FULL_FALLBACK_ID = SRE.id(
            "item/skins/revolver/revolver_xueyujihai");
    private static final ResourceLocation OVERLAY_FALLBACK_ID = SRE.id(
            "item/skins/revolver/revolver_xueyujihai_in_hand_overlay");
    /** 动画元数据（不是模型，从资源包读取）。 */
    private static final ResourceLocation ANIM_META = SRE.id("skins/xueyujihai/idle_animation.json");

    private static final RandomSource RANDOM = RandomSource.create(42L);
    private static final long IDLE_START_NANOS = System.nanoTime();

    /** 原版物品模型使用的半透明裁剪层：不写深度，避免把黑铁片等细节裁掉。 */
    private static final RenderType GUN_LAYER = Sheets.translucentCullBlockSheet();

    /** 任意角度元素（圆管黑铁面 / 黑铁外冠）的自定义四边形网格。 */
    private static final ResourceLocation TUBE_MESH = SRE.id("skins/xueyujihai/tube_mesh.json");
    private static final ResourceLocation SKIN_TEXTURE = SRE.id("item/skins/revolver/revolver_xueyujihai");
    private static final RenderType TUBE_LAYER = RenderType.create("xueyu_tube",
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(TextureAtlas.LOCATION_BLOCKS, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY)
                    .createCompositeState(true));

    private static TubeMesh tubeMesh;
    private static boolean tubeMeshLoaded;

    private static IdleAnimation animation;
    private static boolean animationLoaded;
    private static boolean debugLogged;

    private XueyujihaiGunOverlayRenderer() {
    }

    // ===== 公开入口 =====

    /**
     * 由 {@code XingguangItemSpinMixin} 在 renderItem HEAD 调用，并取消原版第一人称渲染。
     * 切枪旋转只作用于枪；手模保持静止。
     */
    public static void renderFirstPerson(PoseStack poseStack, MultiBufferSource buffer, int light,
            AbstractClientPlayer player) {
        ItemTransform fp = firstPersonTransform();
        IdleAnimation anim = idleAnimation();
        float time = idleTime(anim);

        // 一次性诊断：确认运行中的皮肤包是否包含拆分模型/自定义网格。
        if (!debugLogged) {
            debugLogged = true;
            logModel("full_static", FULL_STATIC_ID);
            logModel("overlay_static", OVERLAY_STATIC_ID);
            SRE.LOGGER.info("[XueyuDebug] bones={} tubeMeshQuads={}",
                    anim.bones().length, tubeMesh().quads().size());
        }

        // 1) 完整枪模（含握把）：原版半透明裁剪层。
        poseStack.pushPose();
        XueyujihaiGunManager.applyItem(poseStack);
        renderGunPass(FULL_STATIC_ID, FULL_FALLBACK_ID, GUN_LAYER, fp, anim, time, poseStack, buffer, light);
        renderTube(poseStack, buffer, light, fp);
        poseStack.popPose();

        // 2) 手模：不带自转，NO_DEPTH。
        XingguangHandRenderer.renderXueyuGunInItemSpace(poseStack, buffer, light, player);

        // 3) 覆盖层（枪体/翅膀/指环）：同样用原版半透明裁剪层，画在手之后。
        poseStack.pushPose();
        XueyujihaiGunManager.applyItem(poseStack);
        renderGunPass(OVERLAY_STATIC_ID, OVERLAY_FALLBACK_ID, GUN_LAYER, fp, anim, time, poseStack, buffer, light);
        renderTube(poseStack, buffer, light, fp);
        poseStack.popPose();

        // 4) 枪口粒子最后画。
        SREClient.handParticleManager.render(poseStack, buffer, light);
    }

    // ===== 渲染 =====

    private static void renderGunPass(ResourceLocation staticId, ResourceLocation fallbackId, RenderType layer,
            ItemTransform fp, IdleAnimation anim, float time, PoseStack poseStack,
            MultiBufferSource buffer, int light) {
        BakedModel staticModel = resolveModel(staticId);
        boolean animated = staticModel != null && anim != null && anim.bones().length > 0;

        if (!animated) {
            // 素材包缺拆分文件/动画：退回旧整体模型，保持至少能显示。
            BakedModel fallback = resolveModel(fallbackId);
            if (fallback != null) {
                renderQuads(fallback, layer, fp, poseStack, buffer, light);
                flush(buffer);
            }
            return;
        }

        renderQuads(staticModel, layer, fp, poseStack, buffer, light);
        for (BoneModel bone : anim.bones()) {
            BakedModel boneModel = resolveModel(bone.model());
            if (boneModel == null) {
                continue;
            }
            poseStack.pushPose();
            fp.apply(false, poseStack);
            applyBone(poseStack, bone, time);
            drawQuads(boneModel, layer, poseStack, buffer, light);
            poseStack.popPose();
        }
        flush(buffer);
    }

    private static void renderQuads(BakedModel model, RenderType layer, ItemTransform fp,
            PoseStack poseStack, MultiBufferSource buffer, int light) {
        poseStack.pushPose();
        fp.apply(false, poseStack);
        drawQuads(model, layer, poseStack, buffer, light);
        poseStack.popPose();
    }

    private static void drawQuads(BakedModel model, RenderType layer, PoseStack poseStack,
            MultiBufferSource buffer, int light) {
        VertexConsumer consumer = buffer.getBuffer(layer);
        PoseStack.Pose pose = poseStack.last();
        List<BakedQuad> quads = model.getQuads(null, null, RANDOM);
        for (BakedQuad quad : quads) {
            consumer.putBulkData(pose, quad, 1.0F, 1.0F, 1.0F, 1.0F, light, OverlayTexture.NO_OVERLAY);
        }
    }

    private static void flush(MultiBufferSource buffer) {
        if (buffer instanceof MultiBufferSource.BufferSource source) {
            source.endBatch();
        }
    }

    /** 画 24 段圆管 + 32 片外冠的自定义四边形网格（任意角度元素）。 */
    private static void renderTube(PoseStack poseStack, MultiBufferSource buffer, int light, ItemTransform fp) {
        TubeMesh mesh = tubeMesh();
        if (mesh.quads().isEmpty()) {
            return;
        }
        var atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite sprite = atlas.getSprite(SKIN_TEXTURE);
        poseStack.pushPose();
        fp.apply(false, poseStack);
        VertexConsumer consumer = buffer.getBuffer(TUBE_LAYER);
        PoseStack.Pose pose = poseStack.last();
        for (MeshQuad q : mesh.quads()) {
            for (int i = 0; i < 4; i++) {
                float x = q.p()[i * 3], y = q.p()[i * 3 + 1], z = q.p()[i * 3 + 2];
                float u = q.uv()[i * 2], v = q.uv()[i * 2 + 1];
                consumer.addVertex(pose, x, y, z)
                        .setColor(1.0F, 1.0F, 1.0F, 1.0F)
                        .setUv(sprite.getU(u / 16.0F), sprite.getV(v / 16.0F))
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light)
                        .setNormal(pose, q.n()[0], q.n()[1], q.n()[2]);
            }
        }
        poseStack.popPose();
        flush(buffer);
    }

    private static TubeMesh tubeMesh() {
        if (tubeMeshLoaded) {
            return tubeMesh;
        }
        tubeMeshLoaded = true;
        try {
            var resource = Minecraft.getInstance().getResourceManager().getResource(TUBE_MESH);
            if (resource.isEmpty()) {
                return tubeMesh = new TubeMesh(List.of());
            }
            try (InputStream in = resource.get().open()) {
                JsonObject root = JsonParser.parseReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                List<MeshQuad> quads = new ArrayList<>();
                for (JsonElement element : root.getAsJsonArray("quads")) {
                    JsonObject o = element.getAsJsonObject();
                    quads.add(new MeshQuad(flatten(o.get("p"), 12), flatten(o.get("uv"), 8), flatten(o.get("n"), 3)));
                }
                return tubeMesh = new TubeMesh(quads);
            }
        } catch (Exception e) {
            SRE.LOGGER.warn("[Xueyu] 读取 tube_mesh 失败: {}", e.toString());
            return tubeMesh = new TubeMesh(List.of());
        }
    }

    private static float[] flatten(JsonElement element, int expected) {
        List<Float> values = new ArrayList<>();
        if (element != null && element.isJsonArray()) {
            for (JsonElement x : element.getAsJsonArray()) {
                if (x.isJsonArray()) {
                    for (JsonElement y : x.getAsJsonArray()) {
                        values.add(y.getAsFloat());
                    }
                } else {
                    values.add(x.getAsFloat());
                }
            }
        }
        float[] out = new float[expected];
        for (int i = 0; i < expected && i < values.size(); i++) {
            out[i] = values.get(i);
        }
        return out;
    }

    // ===== 骨骼动画 =====

    private static void applyBone(PoseStack poseStack, BoneModel bone, float time) {
        // 元数据里是模型像素单位（0~16），但烘焙后的方块模型是 1/16 方块单位，
        // poseStack 也是方块单位；这里必须 /16，否则会绕 8~12 格外的枢轴旋转 → 翅膀飞出屏幕。
        final float unit = 1.0F / 16.0F;
        if (bone.rotation()) {
            float angle = sampleRotation(bone.rotKeys(), time);
            if (angle == 0.0F) {
                return;
            }
            float px = bone.pivotX() * unit;
            float py = bone.pivotY() * unit;
            float pz = bone.pivotZ() * unit;
            poseStack.translate(px, py, pz);
            Axis axis = switch (bone.axis()) {
                case "x" -> Axis.XP;
                case "y" -> Axis.YP;
                default -> Axis.ZP;
            };
            poseStack.mulPose(axis.rotationDegrees(angle));
            poseStack.translate(-px, -py, -pz);
        } else {
            float[] d = samplePosition(bone.posKeys(), time);
            if (d[0] != 0.0F || d[1] != 0.0F || d[2] != 0.0F) {
                poseStack.translate(d[0] * unit, d[1] * unit, d[2] * unit);
            }
        }
    }

    private static float sampleRotation(RotKey[] keys, float time) {
        if (keys.length == 0) {
            return 0.0F;
        }
        if (keys.length == 1 || time <= keys[0].time()) {
            return keys[0].angle();
        }
        int i = 0;
        while (i < keys.length - 1 && time >= keys[i + 1].time()) {
            i++;
        }
        if (i >= keys.length - 1) {
            return keys[keys.length - 1].angle();
        }
        float t1 = keys[i].time(), t2 = keys[i + 1].time();
        float u = t2 > t1 ? (time - t1) / (t2 - t1) : 0.0F;
        float p0 = keys[Math.max(0, i - 1)].angle();
        float p1 = keys[i].angle();
        float p2 = keys[i + 1].angle();
        float p3 = keys[Math.min(keys.length - 1, i + 2)].angle();
        return catmull(p0, p1, p2, p3, u);
    }

    private static float[] samplePosition(PosKey[] keys, float time) {
        if (keys.length == 0) {
            return new float[] { 0.0F, 0.0F, 0.0F };
        }
        if (keys.length == 1 || time <= keys[0].time()) {
            return new float[] { keys[0].x(), keys[0].y(), keys[0].z() };
        }
        int i = 0;
        while (i < keys.length - 1 && time >= keys[i + 1].time()) {
            i++;
        }
        if (i >= keys.length - 1) {
            PosKey k = keys[keys.length - 1];
            return new float[] { k.x(), k.y(), k.z() };
        }
        float t1 = keys[i].time(), t2 = keys[i + 1].time();
        float u = t2 > t1 ? (time - t1) / (t2 - t1) : 0.0F;
        PosKey k0 = keys[Math.max(0, i - 1)];
        PosKey k1 = keys[i];
        PosKey k2 = keys[i + 1];
        PosKey k3 = keys[Math.min(keys.length - 1, i + 2)];
        return new float[] {
                catmull(k0.x(), k1.x(), k2.x(), k3.x(), u),
                catmull(k0.y(), k1.y(), k2.y(), k3.y(), u),
                catmull(k0.z(), k1.z(), k2.z(), k3.z(), u),
        };
    }

    private static float catmull(float p0, float p1, float p2, float p3, float u) {
        float u2 = u * u;
        float u3 = u2 * u;
        return 0.5F * ((2.0F * p1)
                + (-p0 + p2) * u
                + (2.0F * p0 - 5.0F * p1 + 4.0F * p2 - p3) * u2
                + (-p0 + 3.0F * p1 - 3.0F * p2 + p3) * u3);
    }

    private static float idleTime(IdleAnimation anim) {
        if (anim == null || anim.length() <= 0.0F) {
            return 0.0F;
        }
        float seconds = (System.nanoTime() - IDLE_START_NANOS) * 1.0E-9F;
        return seconds % anim.length();
    }

    // ===== 动画元数据 =====

    private static IdleAnimation idleAnimation() {
        if (animationLoaded) {
            return animation;
        }
        animationLoaded = true;
        try {
            var resource = Minecraft.getInstance().getResourceManager().getResource(ANIM_META);
            if (resource.isEmpty()) {
                return animation = new IdleAnimation(5.6F, new BoneModel[0]);
            }
            try (InputStream in = resource.get().open()) {
                JsonObject root = JsonParser.parseReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                float length = root.get("length").getAsFloat();
                JsonArray bonesJson = root.getAsJsonArray("bones");
                List<BoneModel> bones = new ArrayList<>();
                for (JsonElement element : bonesJson) {
                    JsonObject o = element.getAsJsonObject();
                    ResourceLocation model = ResourceLocation.tryParse(o.get("model").getAsString());
                    if (model == null) {
                        continue;
                    }
                    boolean rotation = "rotation".equals(o.get("type").getAsString());
                    String axis = o.has("axis") ? o.get("axis").getAsString() : "z";
                    float px = 0.0F, py = 0.0F, pz = 0.0F;
                    if (o.has("pivot")) {
                        JsonArray p = o.getAsJsonArray("pivot");
                        px = p.get(0).getAsFloat();
                        py = p.get(1).getAsFloat();
                        pz = p.get(2).getAsFloat();
                    }
                    JsonArray keys = o.getAsJsonArray("keys");
                    if (rotation) {
                        RotKey[] rot = new RotKey[keys.size()];
                        for (int i = 0; i < keys.size(); i++) {
                            JsonArray k = keys.get(i).getAsJsonArray();
                            rot[i] = new RotKey(k.get(0).getAsFloat(), k.get(1).getAsFloat());
                        }
                        bones.add(new BoneModel(model, true, axis, px, py, pz, rot, null));
                    } else {
                        PosKey[] pos = new PosKey[keys.size()];
                        for (int i = 0; i < keys.size(); i++) {
                            JsonArray k = keys.get(i).getAsJsonArray();
                            pos[i] = new PosKey(k.get(0).getAsFloat(),
                                    k.get(1).getAsFloat(), k.get(2).getAsFloat(), k.get(3).getAsFloat());
                        }
                        bones.add(new BoneModel(model, false, axis, px, py, pz, null, pos));
                    }
                }
                return animation = new IdleAnimation(length, bones.toArray(new BoneModel[0]));
            }
        } catch (Exception e) {
            SRE.LOGGER.warn("[Xueyu] 读取 idle 动画失败: {}", e.toString());
            return animation = new IdleAnimation(5.6F, new BoneModel[0]);
        }
    }

    /** 覆盖层模型的 firstperson 变换；缺失时退回无变换。 */
    private static ItemTransform firstPersonTransform() {
        BakedModel overlay = resolveModel(OVERLAY_FALLBACK_ID);
        if (overlay == null) {
            return ItemTransform.NO_TRANSFORM;
        }
        return overlay.getTransforms().getTransform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
    }

    private static void logModel(String label, ResourceLocation id) {
        BakedModel model = resolveModel(id);
        SRE.LOGGER.info("[XueyuDebug] {} resolved={} quads={} id={}", label,
                model != null, model == null ? -1 : model.getQuads(null, null, RANDOM).size(), id);
    }

    private static BakedModel resolveModel(ResourceLocation id) {
        var modelManager = Minecraft.getInstance().getModelManager();
        BakedModel model = ((FabricBakedModelManager) (Object) modelManager).getModel(id);
        return model == null || model == modelManager.getMissingModel() ? null : model;
    }

    private record RotKey(float time, float angle) {
    }

    private record PosKey(float time, float x, float y, float z) {
    }

    private record BoneModel(ResourceLocation model, boolean rotation, String axis,
            float pivotX, float pivotY, float pivotZ, RotKey[] rotKeys, PosKey[] posKeys) {
    }

    private record IdleAnimation(float length, BoneModel[] bones) {
    }

    private record MeshQuad(float[] p, float[] uv, float[] n) {
    }

    private record TubeMesh(List<MeshQuad> quads) {
    }
}
