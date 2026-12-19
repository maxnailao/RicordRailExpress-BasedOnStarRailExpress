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

    /**
     * 检视红光特效层：纯顶点色（POSITION_COLOR）+ 加色混合 + 不写深度不测深度，
     * 由代码直接画径向渐变发光圆盘（无需额外贴图），用于抖动红光闪耀与飞行时手枪间红光。
     */
    private static final RenderType GLOW_LAYER = RenderType.create("xueyu_red_glow",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 256, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.ADDITIVE_TRANSPARENCY)
                    // 参与深度测试（枪模会写深度）：被枪体/宝石挡住的半面不会透出来，避免穿模
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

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

        // 4) 枪口粒子。
        SREClient.handParticleManager.render(poseStack, buffer, light);

        // 5) 检视红光特效：抖动时枪身红光闪耀 + 浮空时手与枪之间间歇红色闪光。
        renderInspectGlow(poseStack, buffer, fp);
    }

    // ===== 检视红光特效 =====

    /**
     * 宝石外表面发光点（模型空间方块单位，模型像素 /16，略向外偏以贴合宝石表面）：
     * 枪口凸面红晶（顶面）、尾心血晶（后表面）、左右侧心血晶（左右外侧面）。
     */
    private static final float[] GEM_POS = {
            0.5000F, 0.7200F, -0.0340F,
            0.5000F, 0.6510F, 0.8400F,
            0.3850F, 0.6575F, 0.7430F,
            0.6150F, 0.6575F, 0.7430F
    };
    /** 各宝石的发光半径（模型空间方块单位，按宝石实际大小）。 */
    private static final float[] GEM_RADIUS = { 0.09F, 0.10F, 0.065F, 0.065F };
    /** 各宝石的基础发光强度系数。 */
    private static final float[] GEM_ALPHA = { 0.28F, 0.32F, 0.20F, 0.20F };

    private static void renderInspectGlow(PoseStack poseStack, MultiBufferSource buffer, ItemTransform fp) {
        // 只在宝石位置发光：模型空间绘制，随枪体抖动/浮空/自转一起运动。
        boolean any = false;
        for (int i = 0; i < 4; i++) {
            if (XueyujihaiInspectAnimation.gemGlowIntensity(i) > 0.002F) {
                any = true;
                break;
            }
        }
        if (!any) {
            return;
        }
        poseStack.pushPose();
        XueyujihaiGunManager.applyItem(poseStack);
        fp.apply(false, poseStack);
        VertexConsumer vc = buffer.getBuffer(GLOW_LAYER);
        PoseStack.Pose pose = poseStack.last();
        for (int i = 0; i < 4; i++) {
            float intensity = XueyujihaiInspectAnimation.gemGlowIntensity(i);
            if (intensity <= 0.002F) {
                continue;
            }
            int p = i * 3;
            addGlowSphere(pose, vc,
                    GEM_POS[p], GEM_POS[p + 1], GEM_POS[p + 2],
                    GEM_RADIUS[i], GEM_ALPHA[i] * intensity);
        }
        poseStack.popPose();
        flush(buffer);
    }

    /**
     * 在模型/底空间的宝石表面画两片正交的柔和径向光晕（深红渐变：外圈暗酒红 → 中圈血红 → 内芯深宝石红）。
     * 多层颜色叠加让红色更有层次与深度，同时保持高透明度不刺眼。
     */
    private static void addGlowSphere(PoseStack.Pose pose, VertexConsumer vc,
            float cx, float cy, float cz, float radius, float alpha) {
        for (int plane = 0; plane < 2; plane++) {
            addGlowDisc(pose, vc, cx, cy, cz, radius * 2.0F, 0.30F, 0.012F, 0.022F, alpha * 0.14F, plane);
            addGlowDisc(pose, vc, cx, cy, cz, radius * 1.25F, 0.52F, 0.024F, 0.052F, alpha * 0.30F, plane);
            addGlowDisc(pose, vc, cx, cy, cz, radius * 0.62F, 0.74F, 0.055F, 0.085F, alpha * 0.42F, plane);
        }
    }

    /**
     * 画一个平滑径向渐变发光圆盘（中心极淡、高斯式快速衰减到边缘完全透明），
     * plane：0=XY 面向镜头，1=XZ，2=YZ。采用多环细分 + 32 段圆周，避免生硬光盘和棱角。
     */
    private static void addGlowDisc(PoseStack.Pose pose, VertexConsumer vc,
            float cx, float cy, float cz, float radius,
            float r, float g, float b, float alpha, int plane) {
        final int segments = 32;
        // 径向高斯近似衰减权重：越往外越透明
        final float[] ringR = { 0.0F, 0.25F, 0.50F, 0.75F, 1.0F };
        final float[] ringA = { 1.0F, 0.74F, 0.32F, 0.08F, 0.0F };
        final int rings = ringR.length;
        var mat = pose.pose();
        for (int ri = 0; ri < rings - 1; ri++) {
            float r0 = ringR[ri], r1 = ringR[ri + 1];
            float a0 = ringA[ri] * alpha, a1 = ringA[ri + 1] * alpha;
            for (int i = 0; i < segments; i++) {
                float ang0 = (float) (i * Math.PI * 2.0D / segments);
                float ang1 = (float) ((i + 1) * Math.PI * 2.0D / segments);
                float c0 = (float) Math.cos(ang0), s0 = (float) Math.sin(ang0);
                float c1 = (float) Math.cos(ang1), s1 = (float) Math.sin(ang1);
                // 内环两点 + 外环两点
                float x00, y00, z00, x01, y01, z01, x10, y10, z10, x11, y11, z11;
                if (plane == 0) {
                    x00 = cx + radius * r0 * c0; y00 = cy + radius * r0 * s0; z00 = cz;
                    x01 = cx + radius * r0 * c1; y01 = cy + radius * r0 * s1; z01 = cz;
                    x10 = cx + radius * r1 * c0; y10 = cy + radius * r1 * s0; z10 = cz;
                    x11 = cx + radius * r1 * c1; y11 = cy + radius * r1 * s1; z11 = cz;
                } else if (plane == 1) {
                    x00 = cx + radius * r0 * c0; y00 = cy; z00 = cz + radius * r0 * s0;
                    x01 = cx + radius * r0 * c1; y01 = cy; z01 = cz + radius * r0 * s1;
                    x10 = cx + radius * r1 * c0; y10 = cy; z10 = cz + radius * r1 * s0;
                    x11 = cx + radius * r1 * c1; y11 = cy; z11 = cz + radius * r1 * s1;
                } else {
                    x00 = cx; y00 = cy + radius * r0 * c0; z00 = cz + radius * r0 * s0;
                    x01 = cx; y01 = cy + radius * r0 * c1; z01 = cz + radius * r0 * s1;
                    x10 = cx; y10 = cy + radius * r1 * c0; z10 = cz + radius * r1 * s0;
                    x11 = cx; y11 = cy + radius * r1 * c1; z11 = cz + radius * r1 * s1;
                }
                vc.addVertex(mat, x00, y00, z00).setColor(r, g, b, a0);
                vc.addVertex(mat, x01, y01, z01).setColor(r, g, b, a0);
                vc.addVertex(mat, x11, y11, z11).setColor(r, g, b, a1);
                vc.addVertex(mat, x00, y00, z00).setColor(r, g, b, a0);
                vc.addVertex(mat, x11, y11, z11).setColor(r, g, b, a1);
                vc.addVertex(mat, x10, y10, z10).setColor(r, g, b, a1);
            }
        }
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

    /**
     * 当前翅膀拍打相位信号（-1..1），直接采样 idle_animation 里主翼骨骼的当前角度。
     * 供检视动画让整枪飞行的起伏/推进节奏与翅膀拍打同步。
     */
    public static float currentWingBeat() {
        IdleAnimation anim = idleAnimation();
        if (anim == null || anim.bones().length == 0) {
            return 0.0F;
        }
        for (BoneModel bone : anim.bones()) {
            if (bone.rotation() && bone.model().getPath().endsWith("_anim_0") && bone.rotKeys() != null) {
                return sampleRotation(bone.rotKeys(), idleTime(anim)) / 14.0F;
            }
        }
        return 0.0F;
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
