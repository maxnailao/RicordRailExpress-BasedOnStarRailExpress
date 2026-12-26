package org.agmas.noellesroles.client.crate;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.content.sticker.StickerCatalog;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.screen.VintageTrainTicketTheme;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.Map;
import java.util.UUID;

/**
 * 玩家开箱出货世界空间展示渲染器（挂接 {@code WorldRenderEvents.AFTER_ENTITIES}）。
 *
 * <p>当附近玩家开箱得出物品时，从胸前箱子处沿抛物线向上弹出对应的物品 3D 模型/贴图，
 * 并在上方悬浮按品质着色的物品名称铭牌；连续开箱时按扇形依次弹出，避免重叠。</p>
 */
@Environment(EnvType.CLIENT)
public final class CrateShowcaseWorldRenderer {

    private static final float[] FAN_X_OFFSETS = {0.0F, -0.58F, 0.58F, -1.02F, 1.02F, -0.32F, 0.32F};
    private static final float[] FAN_Y_EXTRA = {0.0F, 0.14F, 0.18F, 0.30F, 0.34F, 0.44F, 0.48F};

    private CrateShowcaseWorldRenderer() {
    }

    public static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || context.matrixStack() == null || context.consumers() == null) {
            return;
        }
        Map<UUID, CrateShowcaseClient.PlayerCrateState> states = CrateShowcaseClient.states();
        if (states.isEmpty()) {
            return;
        }

        PoseStack poseStack = context.matrixStack();
        MultiBufferSource consumers = context.consumers();
        Vec3 camPos = context.camera().getPosition();
        Quaternionf camRot = context.camera().rotation();
        float tickDelta = mc.getTimer().getGameTimeDeltaPartialTick(true);
        long now = Util.getMillis();
        Player localPlayer = mc.player;
        boolean localFirstPerson = mc.options.getCameraType().isFirstPerson();

        for (Map.Entry<UUID, CrateShowcaseClient.PlayerCrateState> entry : states.entrySet()) {
            CrateShowcaseClient.PlayerCrateState state = entry.getValue();
            if (state.activePops.isEmpty()) {
                continue;
            }
            Player player = level.getPlayerByUUID(entry.getKey());
            if (player == null || player.isRemoved() || player.isInvisible()) {
                continue;
            }
            // 开箱者自己在第一人称 GUI 内无需被胸前悬浮模型遮挡视野；第三人称与旁观/围观者全部可见
            if (localFirstPerson && localPlayer != null && player.getUUID().equals(localPlayer.getUUID())) {
                continue;
            }
            if (player.position().distanceToSqr(camPos) > 48.0 * 48.0) {
                continue;
            }

            Vec3 basePos = player.getPosition(tickDelta);
            float bodyYawRad = Mth.lerp(tickDelta, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
            double forwardX = -Mth.sin(bodyYawRad);
            double forwardZ = Mth.cos(bodyYawRad);
            double rightX = Mth.cos(bodyYawRad);
            double rightZ = Mth.sin(bodyYawRad);

            // 使用快照遍历，避免并发修改
            CrateShowcaseClient.ActivePop[] pops = state.activePops.toArray(new CrateShowcaseClient.ActivePop[0]);
            for (CrateShowcaseClient.ActivePop pop : pops) {
                renderPop(mc, level, poseStack, consumers, camPos, camRot,
                        basePos, forwardX, forwardZ, rightX, rightZ, pop, now);
            }
        }
    }

    private static void renderPop(Minecraft mc, ClientLevel level,
                                  PoseStack poseStack, MultiBufferSource consumers,
                                  Vec3 camPos, Quaternionf camRot,
                                  Vec3 basePos, double forwardX, double forwardZ,
                                  double rightX, double rightZ,
                                  CrateShowcaseClient.ActivePop pop, long now) {
        long ageMs = now - pop.spawnMs;
        if (ageMs < 0L || ageMs >= CrateShowcaseClient.POP_LIFETIME_MS) {
            return;
        }

        float lifeProgress = ageMs / (float) CrateShowcaseClient.POP_LIFETIME_MS;
        // 0 ~ 0.22：快速弹出弧线；0.22 ~ 0.82：悬浮展示并轻微呼吸；0.82 ~ 1.0：优雅缩小渐隐
        float riseT = Mth.clamp(lifeProgress / 0.22F, 0.0F, 1.0F);
        float riseEase = 1.0F - (1.0F - riseT) * (1.0F - riseT) * (1.0F - riseT);

        float fadeT = lifeProgress > 0.82F
                ? Mth.clamp((1.0F - lifeProgress) / 0.18F, 0.0F, 1.0F)
                : 1.0F;

        float scalePop;
        if (lifeProgress < 0.16F) {
            float p = lifeProgress / 0.16F;
            scalePop = VintageTrainTicketTheme.easeOutBack(p);
        } else {
            scalePop = fadeT;
        }
        if (scalePop <= 0.02F) {
            return;
        }

        int slot = Math.floorMod(pop.fanIndex, FAN_X_OFFSETS.length);
        float targetLateral = FAN_X_OFFSETS[slot];
        float targetHeight = 1.98F + FAN_Y_EXTRA[slot];

        // 抛物线跃出 + 轻微悬浮呼吸
        float arcBump = Mth.sin(riseT * Mth.PI) * 0.24F;
        float hoverBob = Mth.sin((ageMs * 0.0048F) + pop.fanIndex) * 0.045F * riseEase;

        double forwardDist = Mth.lerp(riseEase, 0.44, 0.62);
        double lateralDist = targetLateral * riseEase;
        double wx = basePos.x + forwardX * forwardDist + rightX * lateralDist;
        double wy = basePos.y + Mth.lerp(riseEase, 1.06, targetHeight) + arcBump + hoverBob;
        double wz = basePos.z + forwardZ * forwardDist + rightZ * lateralDist;

        boolean highTier = pop.quality >= 4;
        float tierBoost = pop.quality >= 5 ? 1.22F : (highTier ? 1.12F : 1.0F);

        // 1. 渲染开出的物品模型或贴纸贴图
        poseStack.pushPose();
        poseStack.translate(wx - camPos.x, wy - camPos.y, wz - camPos.z);

        if (pop.rewardId != null && pop.rewardId.startsWith("sticker/")) {
            renderStickerQuad(poseStack, consumers, camRot, pop.rewardId.substring("sticker/".length()),
                    0.54F * scalePop * tierBoost, fadeT);
        } else {
            ItemStack stack = resolveRewardStack(pop.rewardId);
            float spinDeg = (ageMs * 0.14F + pop.spinSeed) % 360.0F;
            poseStack.mulPose(Axis.YP.rotationDegrees(spinDeg));
            float itemScale = 0.88F * scalePop * tierBoost;
            poseStack.scale(itemScale, itemScale, itemScale);
            mc.getItemRenderer().renderStatic(
                    stack,
                    ItemDisplayContext.GROUND,
                    LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    poseStack,
                    consumers,
                    level,
                    pop.fanIndex);
        }
        poseStack.popPose();

        // 2. 渲染上方悬浮的品质着色名称铭牌
        renderQualityLabel(mc.font, poseStack, consumers, camRot,
                wx - camPos.x, wy + 0.46F * tierBoost - camPos.y, wz - camPos.z,
                pop, scalePop, fadeT);
    }

    private static ItemStack resolveRewardStack(String rewardId) {
        if (rewardId == null || rewardId.isEmpty()) {
            return new ItemStack(Items.NETHER_STAR);
        }
        if (rewardId.startsWith("musicbox/")) {
            return new ItemStack(Items.MUSIC_DISC_CAT);
        }
        ItemStack skinStack = VintageTrainTicketTheme.resolveSafeSkinStack(rewardId);
        if (skinStack != null && !skinStack.isEmpty()) {
            return skinStack;
        }
        return new ItemStack(Items.NETHER_STAR);
    }

    private static void renderStickerQuad(PoseStack poseStack, MultiBufferSource consumers,
                                          Quaternionf camRot, String stickerId,
                                          float size, float alpha) {
        ResourceLocation tex = StickerCatalog.texture(stickerId);
        if (tex == null) {
            tex = StickerCatalog.fallbackTexture();
        }
        poseStack.mulPose(camRot);
        poseStack.scale(size, -size, size);

        RenderType renderType = RenderType.entityTranslucent(tex);
        VertexConsumer vc = consumers.getBuffer(renderType);
        Matrix4f mat = poseStack.last().pose();
        int a = Mth.clamp((int) (alpha * 255.0F), 16, 255);
        addQuadVertex(vc, mat, -0.5F, -0.5F, 0.0F, 0.0F, a);
        addQuadVertex(vc, mat, 0.5F, -0.5F, 1.0F, 0.0F, a);
        addQuadVertex(vc, mat, 0.5F, 0.5F, 1.0F, 1.0F, a);
        addQuadVertex(vc, mat, -0.5F, 0.5F, 0.0F, 1.0F, a);
    }

    private static void addQuadVertex(VertexConsumer vc, Matrix4f mat,
                                      float x, float y, float u, float v, int alpha) {
        vc.addVertex(mat, x, y, 0.0F)
                .setColor(255, 255, 255, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0.0F, 0.0F, 1.0F);
    }

    private static void renderQualityLabel(Font font, PoseStack poseStack, MultiBufferSource consumers,
                                           Quaternionf camRot, double dx, double dy, double dz,
                                           CrateShowcaseClient.ActivePop pop, float scalePop, float fadeT) {
        int alpha = Mth.clamp((int) (fadeT * 255.0F), 0, 255);
        if (alpha < 14) {
            return;
        }

        String qualityTag = CrateShowcaseClient.qualityLabel(pop.quality);
        String name = (pop.displayName != null && !pop.displayName.isEmpty())
                ? pop.displayName
                : (pop.rewardId != null ? pop.rewardId : "未知物品");
        String prefix = (pop.quality >= 5) ? "★ " : (pop.quality >= 4 ? "✦ " : "");
        Component text = Component.literal(prefix + "[" + qualityTag + "] " + name);

        int rgb = CrateShowcaseClient.worldQualityColor(pop.quality) & 0x00FFFFFF;
        int textColor = (alpha << 24) | rgb;
        int bgAlpha = Mth.clamp((int) (fadeT * (pop.quality >= 4 ? 175.0F : 138.0F)), 0, 255);
        int bgColor = (bgAlpha << 24) | (pop.quality >= 5 ? 0x2A0A0A : (pop.quality >= 4 ? 0x261B06 : 0x101014));

        poseStack.pushPose();
        poseStack.translate(dx, dy, dz);
        poseStack.mulPose(camRot);
        float textScale = 0.019F * Mth.clamp(scalePop, 0.35F, 1.15F);
        poseStack.scale(textScale, -textScale, textScale);

        Matrix4f matrix = poseStack.last().pose();
        float x = -font.width(text) / 2.0F;
        font.drawInBatch(text, x, 0.0F, textColor, false, matrix, consumers,
                Font.DisplayMode.NORMAL, bgColor, LightTexture.FULL_BRIGHT);

        poseStack.popPose();
    }
}
