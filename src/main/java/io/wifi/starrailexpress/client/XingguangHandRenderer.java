package io.wifi.starrailexpress.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import org.joml.Quaternionf;
import io.wifi.starrailexpress.client.model.XingguangHandModel;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;

/**
 * 在握刀手上渲染 {@link XingguangHandModel}。姿态跟随由调用方传入的手臂 ModelPart 提供，
 * 手指开合(curl)由 {@link XingguangPoseManager} 现有相位推导，帧率无关指数平滑。
 */
@Environment(EnvType.CLIENT)
public final class XingguangHandRenderer {

    private XingguangHandRenderer() {}

    /** 自研手部模型总开关：置 false 即完全恢复原状（仅原版手臂持刀），一键回退。 */
    public static boolean ENABLED = true;

    /** 调试探针：置 true 时把手部模型放大2倍，便于确认落点（不再依赖染红，因为 entityTranslucent 顶点色不生效）。 */
    public static boolean DEBUG_FIXED = false;
    private static boolean loggedOnce = false;

    // ===== Phase1 标定旋钮：进游戏按截图微调这几个常量即可 =====
    private static float ANCHOR_X = 0.0F;
    private static float ANCHOR_Y = 9.0F;   // 沿手臂向下到拳头
    private static float ANCHOR_Z = 0.5F;   // 前移贴刀柄

    // ===== renderArmWithItem 相机空间（已施加 applyKnife）的握刀落点标定旋钮 =====
    private static float GRIP_X = 0.0F;
    private static float GRIP_Y = 0.0F;
    private static float GRIP_Z = 0.0F;
    private static boolean gripLoggedOnce = false;

    // ===== renderItem 物品空间（原点≈刀身/拳头，屏幕可见）的落点与缩放旋钮 =====
    // 实测轴向（此空间被旋转过）：ITEM_X=垂直(-上/+下)、ITEM_Y=水平(左右)、ITEM_Z=深度(+后/-前)
    // 1 单位 ≈ 整屏大小，微调必须用 0.05~0.3 量级的小数
    private static float ITEM_X = -0.00F; // 垂直轴：高度已合适，保持
    private static float ITEM_Y = -0.21F; // 水平轴：左右已合适，保持
    private static float ITEM_Z = 0.1F;   // 深度轴：再往里一点（0.3 → 0.4）
    private static float ITEM_SCALE = 0.6F;
    private static boolean itemLoggedOnce = false;

    // ===== 猩红之爪 物品空间落点旋钮（实测轴语义：X=水平 正=右/负=左，Y=垂直 正=上/负=下，与星光互换）=====
    private static float CLAW_X = -0.15F;  // 水平：负=左
    private static float CLAW_Y = 0.05F;    // 垂直：正=上
    private static float CLAW_Z = 0.0F;
    private static float CLAW_SCALE = 0.75F;
    private static boolean clawLoggedOnce = false;

    // ===== 礼装·碧玺 物品空间落点旋钮（同星光轴语义；握把位置接近，先沿用星光锚点）=====
    // 持刀位定稿前先关闭自定义手，避免手模挡住刀身；定稿后再打开并调锚点。
    public static boolean LIZHUANG_HAND_ENABLED = true;
    private static float LIZHUANG_X = 0.05F;
    private static float LIZHUANG_Y = 0.25F;
    private static float LIZHUANG_Z = 0.0F;
    private static float LIZHUANG_SCALE = 0.35F;
    // 手模前后反了：绕自身 Y 轴转 180°。若变成左右反，再改成 XP。
    private static float LIZHUANG_HAND_ROT_Y = 180.0F;
    // “刀刃朝镜头”的枢轴补偿：LizhuangDaoManager.applyItem 在链尾绕握把轴自转了 EDGE_RX，
    // 手模在同一变换链上，这里先用相反的枢轴旋转抵消，保证掌心仍朝镜头、手仍贴在握把上。
    private static float LIZHUANG_EDGE_RX = LizhuangDaoManager.EDGE_RX;
    private static boolean lizhuangLoggedOnce = false;

    // ===== 血狱棘骸（传承枪皮）物品空间落点旋钮 =====
    // 枪模在 renderItem TAIL 时 display 已被 pop，物品空间原点≈握枪的拳心；
    // 手模先放在原点，进游戏按「手是否咬住握把」微调 X/Y/Z 与 rotY。
    // 实测手部轴：X=水平（正=右/负=左）、Y=垂直（正=上/负=下）、Z=深度。
    // 由 firstperson display[-3.60,-3.20,-7.532]/0.65 反推握把相对拳心：
    // 右 +0.07、上 +0.007、深度 +0.086；当前在握把基础上左移 0.037。
    private static float XUEYU_HAND_X = 0.033F;
    private static float XUEYU_HAND_Y = 0.007F;
    private static float XUEYU_HAND_Z = 0.086F;
    private static float XUEYU_HAND_SCALE = 0.60F;
    private static float XUEYU_HAND_ROT_Y = 0.0F;
    private static boolean xueyuLoggedOnce = false;

    private static XingguangHandModel model;
    private static float curlShown = 0.5F;
    private static long lastNanos = 0L;

    public static void render(PoseStack poseStack, MultiBufferSource buffer, int light,
            AbstractClientPlayer player, ModelPart arm) {
        if (!ENABLED) {
            return;
        }
        if (!loggedOnce) {
            loggedOnce = true;
            io.wifi.starrailexpress.SRE.LOGGER.info("[XGHand] render() reached. mainArm={} firstPerson={}",
                    player.getMainArm(), Minecraft.getInstance().options.getCameraType().isFirstPerson());
        }
        if (model == null) {
            model = new XingguangHandModel(
                    Minecraft.getInstance().getEntityModels().bakeLayer(XingguangHandModel.LAYER));
        }
        float curl = updateCurl(player);
        model.fingers.xRot = -0.15F - curl * 1.15F;
        model.thumb.xRot = -0.10F - curl * 0.70F;
        float side = player.getMainArm() == HumanoidArm.LEFT ? -1.0F : 1.0F;
        model.thumb.zRot = side * (0.10F + curl * 0.35F);

        ResourceLocation skin = player.getSkin().texture();
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(skin));

        poseStack.pushPose();
        arm.translateAndRotate(poseStack);
        poseStack.translate(ANCHOR_X, ANCHOR_Y, ANCHOR_Z);
        if (DEBUG_FIXED) {
            poseStack.scale(3.0F, 3.0F, 3.0F);
        }
        model.hand.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY,
                DEBUG_FIXED ? 0xFFFF3030 : 0xFFFFFFFF);
        poseStack.popPose();
    }

    /** 在 renderArmWithItem 的相机空间（已施加 applyKnife）里绘制握刀手，和刀同一变换链，保证一定触发且贴住刀柄。 */
    public static void renderGrip(PoseStack poseStack, MultiBufferSource buffer, int light,
            AbstractClientPlayer player) {
        if (!ENABLED) {
            return;
        }
        if (!gripLoggedOnce) {
            gripLoggedOnce = true;
            io.wifi.starrailexpress.SRE.LOGGER.info("[XGHand] renderGrip called");
        }
        if (model == null) {
            model = new XingguangHandModel(
                    Minecraft.getInstance().getEntityModels().bakeLayer(XingguangHandModel.LAYER));
        }
        float curl = updateCurl(player);
        model.fingers.xRot = -0.15F - curl * 1.15F;
        model.thumb.xRot = -0.10F - curl * 0.70F;
        float side = player.getMainArm() == HumanoidArm.LEFT ? -1.0F : 1.0F;
        model.thumb.zRot = side * (0.10F + curl * 0.35F);

        ResourceLocation skin = player.getSkin().texture();
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(skin));
        poseStack.pushPose();
        poseStack.translate(GRIP_X, GRIP_Y, GRIP_Z);
        if (DEBUG_FIXED) {
            poseStack.scale(3.0F, 3.0F, 3.0F);
        }
        model.hand.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY,
                DEBUG_FIXED ? 0xFFFF3030 : 0xFFFFFFFF);
        poseStack.popPose();
    }

    /** 在 renderItem 的物品空间绘制手部：原点≈刀身/拳头，且用永不遮挡的渲染层绘制。 */
    public static void renderInItemSpace(PoseStack poseStack, MultiBufferSource buffer, int light,
            AbstractClientPlayer player) {
        if (!ENABLED) {
            return;
        }
        if (!itemLoggedOnce) {
            itemLoggedOnce = true;
            io.wifi.starrailexpress.SRE.LOGGER.info("[XGHand] renderInItemSpace called");
        }
        ensureModel();
        applyCurl(player);
        drawAt(poseStack, buffer, light, player, ITEM_X, ITEM_Y, ITEM_Z, ITEM_SCALE);
    }

    /** 猩红之爪专用：同一套手部网格，独立的物品空间落点。切刀窗口内手指由动画通道驱动。 */
    public static void renderClawInItemSpace(PoseStack poseStack, MultiBufferSource buffer, int light,
            AbstractClientPlayer player) {
        if (!ENABLED) {
            return;
        }
        if (!clawLoggedOnce) {
            clawLoggedOnce = true;
            io.wifi.starrailexpress.SRE.LOGGER.info("[XGHand] renderClawInItemSpace called");
        }
        clawGrip(player, ClawFlipManager.curl(), ClawFlipManager.thumbSpread());
        drawAt(poseStack, buffer, light, player, CLAW_X, CLAW_Y, CLAW_Z, CLAW_SCALE);
    }

    /** 礼装·碧玺专用：反手握刀与检视/轻击时由 LizhuangDaoManager 驱动手指开合。 */
    public static void renderLizhuangInItemSpace(PoseStack poseStack, MultiBufferSource buffer, int light,
            AbstractClientPlayer player) {
        if (!ENABLED || !LIZHUANG_HAND_ENABLED) {
            return;
        }
        if (!lizhuangLoggedOnce) {
            lizhuangLoggedOnce = true;
            io.wifi.starrailexpress.SRE.LOGGER.info("[XGHand] renderLizhuangInItemSpace called");
        }
        ensureModel();
        applyCurlCustom(player, LizhuangDaoManager.curl(), LizhuangDaoManager.thumbSpread());

        // 关键：把手画进和刀完全相同的 display 变换链。
        // renderItem TAIL 时，刀的 ItemTransform 已经被 pop；这里按 _in_hand 的第一人称
        // display（translation [0,2,0]·1/16、rotation z 180°、scale 0.7）重新施加一遍，
        // 再把手的锚点放到握把（模型 y≈2.8 → 2.8/16 格）。
        poseStack.pushPose();
        poseStack.translate(0.0F, 2.0F * 0.0625F, 0.0F);
        poseStack.mulPose(new Quaternionf().rotationXYZ(0.0F, 0.0F, (float) Math.toRadians(180.0)));
        poseStack.scale(0.7F, 0.7F, 0.7F);
        drawAt(poseStack, buffer, light, player, -0.08F, -0.42F, 0.0F, 0.6F,
                LIZHUANG_HAND_ROT_Y);
        poseStack.popPose();
    }

    /**
     * 血狱棘骸（传承枪皮）专用：同一套手部网格，握把锚点独立。
     * 切枪窗口内由 {@link XueyujihaiGunManager#handCurl()} 驱动手指逐根攥紧。
     */
    public static void renderXueyuGunInItemSpace(PoseStack poseStack, MultiBufferSource buffer, int light,
            AbstractClientPlayer player) {
        if (!ENABLED) {
            return;
        }
        if (!xueyuLoggedOnce) {
            xueyuLoggedOnce = true;
            io.wifi.starrailexpress.SRE.LOGGER.info("[XGHand] renderXueyuGunInItemSpace called");
        }
        ensureModel();
        applyCurlCustom(player, XueyujihaiGunManager.handCurl(), 0.0F);
        drawAt(poseStack, buffer, light, player,
                XUEYU_HAND_X, XUEYU_HAND_Y, XUEYU_HAND_Z,
                XUEYU_HAND_SCALE, XUEYU_HAND_ROT_Y);
    }

    private static void ensureModel() {
        if (model == null) {
            model = new XingguangHandModel(
                    Minecraft.getInstance().getEntityModels().bakeLayer(XingguangHandModel.LAYER));
        }
    }

    private static void applyCurl(AbstractClientPlayer player) {
        float curl = updateCurl(player);
        model.fingers.xRot = -0.15F - curl * 1.15F;
        model.thumb.xRot = -0.10F - curl * 0.70F;
        float side = player.getMainArm() == HumanoidArm.LEFT ? -1.0F : 1.0F;
        model.thumb.zRot = side * (0.10F + curl * 0.35F);
    }

    /** 两把刀共用右手与指节姿态，握点由各自的刀柄决定。 */
    static ModelPart clawGrip(AbstractClientPlayer player, float curl, float spread) {
        ensureModel();
        if (curl >= 0.0F) {
            applyCurlCustom(player, curl, spread);
        } else {
            applyCurl(player);
        }
        return model.hand;
    }

    /** 切刀动画专用：curl 直接给值(0摊开~1攥拳)，spread 控制拇指张开（翻刀段短暂开掌）。 */
    private static void applyCurlCustom(AbstractClientPlayer player, float curl, float spread) {
        model.fingers.xRot = -0.15F - curl * 1.15F;
        model.thumb.xRot = -0.10F - (1.0F - spread) * curl * 0.70F;
        float side = player.getMainArm() == HumanoidArm.LEFT ? -1.0F : 1.0F;
        model.thumb.zRot = side * (0.10F + curl * 0.35F + spread * 0.45F);
    }

    private static void drawAt(PoseStack poseStack, MultiBufferSource buffer, int light,
            AbstractClientPlayer player, float x, float y, float z, float scale) {
        drawAt(poseStack, buffer, light, player, x, y, z, scale, 0.0F);
    }

    private static void drawAt(PoseStack poseStack, MultiBufferSource buffer, int light,
            AbstractClientPlayer player, float x, float y, float z, float scale, float rotY) {
        ResourceLocation skin = player.getSkin().texture();
        // 最高显示优先级：先冲掉刀等已提交几何，再提交手并立即冲刷，手永远是本帧最后绘制者。
        if (buffer instanceof MultiBufferSource.BufferSource flushItem) {
            flushItem.endBatch();
        }
        VertexConsumer consumer = buffer.getBuffer(handLayer(skin));
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        float s = scale * (DEBUG_FIXED ? 2.0F : 1.0F);
        poseStack.scale(s, s, s);
        if (rotY != 0.0F) {
            poseStack.mulPose(Axis.YP.rotationDegrees(rotY));
        }
        model.hand.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        poseStack.popPose();
        if (buffer instanceof MultiBufferSource.BufferSource flushHand) {
            flushHand.endBatch();
        }
    }

    /** 永不遮挡的手部渲染层：entity 顶点格式 + 皮肤贴图 + NO_DEPTH_TEST，手永远画在刀前面。 */
    private static RenderType handLayer(ResourceLocation skin) {
        return RenderType.create("xingguang_hand_nodepth",
                DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, false,
                RenderType.CompositeState.builder()
                        .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(skin, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setLightmapState(RenderStateShard.LIGHTMAP)
                        .setOverlayState(RenderStateShard.OVERLAY)
                        .createCompositeState(true));
    }

    private static void xingguang$probe(PoseStack g, VertexConsumer consumer, int light,
            float x, float y, float z, float scale) {
        g.pushPose();
        g.translate(x, y, z);
        g.scale(scale, scale, scale);
        model.hand.render(g, consumer, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        g.popPose();
    }

    private static float updateCurl(AbstractClientPlayer player) {
        boolean tight = XingguangPoseManager.isSlashing() || XingguangPoseManager.isFlipping()
                || XingguangPoseManager.isStabOut() || XingguangPoseManager.isStabReturn()
                || XingguangPoseManager.isPossessing() || XingguangPoseManager.itemSpinActive();
        float target = tight ? 1.0F : 0.5F;
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.0F : Math.min(0.1F, (now - lastNanos) * 1.0E-9F);
        lastNanos = now;
        float f = 1.0F - (float) Math.pow(0.5, dt / 0.08F);
        curlShown += (target - curlShown) * f;
        return curlShown;
    }
}
