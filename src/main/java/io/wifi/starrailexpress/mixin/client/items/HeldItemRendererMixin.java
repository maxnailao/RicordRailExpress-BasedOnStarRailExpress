package io.wifi.starrailexpress.mixin.client.items;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.ClawFlipManager;
import io.wifi.starrailexpress.client.LizhuangDaoManager;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.XingguangHandRenderer;
import io.wifi.starrailexpress.client.XingguangPoseManager;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.HeldLikeRevolver;
import io.wifi.starrailexpress.client.render.SniperLaserDotRenderer;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.MatrixParticleManager;
import io.wifi.starrailexpress.util.MatrixUtils;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaKnifeAnim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class HeldItemRendererMixin {

    private int xg$probeCounter = 0;

    @Shadow
    private ItemStack mainHandItem;

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private ItemRenderer itemRenderer;

    @Inject(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V", shift = At.Shift.AFTER))
    private void tmm$itemVFX(LivingEntity entity, ItemStack stack, ItemDisplayContext renderMode, boolean leftHanded,
            PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
        if (entity instanceof Player playerEntity && !renderMode.firstPerson() && stack.is(TMMItems.XM_20)) {
            sre$captureXm20WorldAnchors(playerEntity, stack, renderMode, leftHanded, matrices);
        }
        if (SRE.isLobby)
            return;
        if (renderMode.firstPerson()) {
            // 血狱棘骸：枪口粒子要画在覆盖层之后，由 XingguangItemSpinMixin TAIL 接管。
            Minecraft client = Minecraft.getInstance();
            boolean xueyuMainHand = !leftHanded
                    && client.player != null
                    && entity == client.player
                    && io.wifi.starrailexpress.client.XueyujihaiGunManager.isXueyuGun(stack);
            if (!xueyuMainHand) {
                SREClient.handParticleManager.render(matrices, vertexConsumers, light);
            }
        }

        if (entity instanceof Player playerEntity
                && (stack.is(TMMItemTags.HELD_LIKE_GUNS_ITEMS)
                        || (this.mainHandItem.getItem() instanceof HeldLikeRevolver)
                        || io.wifi.starrailexpress.customitem.CustomItemLoader.isHeldLikeRevolver(stack))) {
            if (playerEntity.getUUID() != Minecraft.getInstance().player.getUUID()) {
                MatrixParticleManager.muzzlePosForPlayer$set(playerEntity, MatrixUtils.matrixToVec(matrices));
            } else if (!renderMode.firstPerson()) {
                MatrixParticleManager.muzzlePosForPlayer$set(playerEntity, MatrixUtils.matrixToVec(matrices));
            }
        }
    }

    @WrapMethod(method = "renderArmWithItem")
    private void xingguang$armKnifePose(AbstractClientPlayer player, float partialTicks, float pitch,
            InteractionHand hand, float swingProgress, ItemStack stack, float equippedProgress,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, Operation<Void> original) {
        if (hand == InteractionHand.MAIN_HAND && player == this.minecraft.player
                && (++this.xg$probeCounter % 40 == 0)) {
            SRE.LOGGER.info("[XGHand] armWithItem path='{}' isXG={} skin='{}'",
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(),
                    XingguangPoseManager.isXingguangKnife(stack),
                    io.wifi.starrailexpress.util.ItemSkinManager.getEquippedSkin(player, stack));
        }
        if (hand == InteractionHand.MAIN_HAND && player == minecraft.player
                && io.wifi.starrailexpress.client.BloodletterRenderer.render(
                        player, stack, swingProgress, poseStack, buffer, packedLight)) {
            return;
        }
        boolean override = !SRE.isLobby && hand == InteractionHand.MAIN_HAND
                && player == this.minecraft.player && XingguangPoseManager.isXingguangKnife(stack);
        // 猩红之爪：切刀窗口接管手臂链（常驻持握仍走原版，不影响已定稿姿态）；
        // 奔跑持刀通道叠加生效，且"退出奔跑回落期"也要保持接管，防止姿态突跳
        boolean clawFlip = !SRE.isLobby && hand == InteractionHand.MAIN_HAND
                && player == this.minecraft.player
                && XingguangPoseManager.isXinghongClaw(stack)
                && (ClawFlipManager.camActive() || ClawFlipManager.sprintHoldActive());
        // 礼装·碧玺：常驻反手握刀 + 检视/轻击/举刀/重击，手臂链全程接管
        boolean lizhuang = !SRE.isLobby && hand == InteractionHand.MAIN_HAND
                && player == this.minecraft.player
                && LizhuangDaoManager.isLizhuangDao(stack);
        // 血狱棘骸（传承枪皮）：只在切枪窗口接管手臂；常驻持枪走原版姿态
        boolean xueyu = !SRE.isLobby && hand == InteractionHand.MAIN_HAND
                && player == this.minecraft.player
                && io.wifi.starrailexpress.client.XueyujihaiGunManager.isXueyuGun(stack);
        if (hand == InteractionHand.MAIN_HAND && player == this.minecraft.player
                && stack.is(CharaItems.KNIFE)) {
            poseStack.pushPose();
            try {
                CharaKnifeAnim.applyArm(poseStack, player, stack, partialTicks);
                float swing = CharaKnifeAnim.suppressVanillaSwing() ? 0F : swingProgress;
                float equip = CharaKnifeAnim.suppressEquip() ? 0F : equippedProgress;
                original.call(player, partialTicks, pitch, hand, swing, stack, equip,
                        poseStack, buffer, packedLight);
            } finally {
                poseStack.popPose();
            }
            return;
        }
        if (!override && !clawFlip && !lizhuang && !xueyu) {
            original.call(player, partialTicks, pitch, hand, swingProgress, stack, equippedProgress,
                    poseStack, buffer, packedLight);
            return;
        }
        // 星光皮肤独占：先施加我们自己的劈砍/持刀姿态，再以 swingProgress=0 调用原版，
        // 彻底掐掉原版"挥东西"动画，避免两套动作重合。其他物品/视角原样保留原版挥动。
        if (override) {
            XingguangPoseManager.applyKnife(poseStack);
        }
        if (clawFlip) {
            ClawFlipManager.applySprintCam(poseStack);
            ClawFlipManager.applyCam(poseStack);
        }
        if (lizhuang) {
            LizhuangDaoManager.applyCam(poseStack);
        }
        if (xueyu) {
            io.wifi.starrailexpress.client.XueyujihaiGunManager.applyCam(poseStack);
        }
        // 星光分支与爪子/碧玺动画窗口照旧掐零摆臂；仅"爪子+奔跑持刀无窗口"保留原版跑步摆臂。
        // 血狱棘骸只在切枪/检视窗口掐摆臂，常驻持枪保留原版动作（开火/近战不丢 swing）。
        boolean xueyuBusy = io.wifi.starrailexpress.client.XueyujihaiGunManager.drawActive()
                || io.wifi.starrailexpress.client.XueyujihaiInspectAnimation.isActive();
        float swingArg;
        if (xueyu && !xueyuBusy) {
            swingArg = swingProgress;
        } else {
            swingArg = (clawFlip && !override && !ClawFlipManager.camActive())
                    ? swingProgress : 0.0F;
        }
        // 血狱棘骸切枪/检视期间掐掉原版抬枪（equipProgress），避免与自定义起手叠加成两段动作
        float equipArg = (xueyu && xueyuBusy)
                ? 0.0F : equippedProgress;
        original.call(player, partialTicks, pitch, hand, swingArg, stack, equipArg,
                poseStack, buffer, packedLight);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void chara$showRealKnife(CallbackInfo ci) {
        if (SRE.isLobby || minecraft.player == null) return;
        // 原版会等旧物品完全降下才换模型，导致 350ms 翻腕的前半段不可见。
        ItemStack next = minecraft.player.getMainHandItem();
        if (next != mainHandItem && next.is(CharaItems.KNIFE) && CharaItems.awakened(next)) mainHandItem = next;
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;matches(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean tmm$ignoreNbtUpdateForRevolver(boolean original, @Local(ordinal = 0) ItemStack newItemStack) {
        if (SRE.isLobby)
            return original;
        if (!original) {
            if (this.mainHandItem.is(TMMItemTags.HELD_LIKE_GUNS_ITEMS) && newItemStack.is(TMMItemTags.HELD_LIKE_GUNS_ITEMS)
                    || (this.mainHandItem.getItem() instanceof HeldLikeRevolver)
                    || (io.wifi.starrailexpress.customitem.CustomItemLoader.isHeldLikeRevolver(this.mainHandItem)
                            && ItemStack.isSameItemSameComponents(this.mainHandItem, newItemStack))) {
                return true;
            }
        }
        return original;
    }

    private void sre$captureXm20WorldAnchors(Player player, ItemStack stack, ItemDisplayContext renderMode,
            boolean leftHanded, PoseStack matrices) {
        Camera camera = this.minecraft.gameRenderer.getMainCamera();
        if (camera == null) {
            return;
        }
        BakedModel model = this.itemRenderer.getModel(stack, player.level(), player, player.getId());
        matrices.pushPose();
        model.getTransforms().getTransform(renderMode).apply(leftHanded, matrices);
        matrices.translate(-0.5F, -0.5F, -0.5F);
        Matrix4f pose = matrices.last().pose();
        Vec3 camPos = camera.getPosition();

        // XM-20 模型精确基准点（对应 snow_hunter_sniper.bbmodel）：
        // peq_laser_cap 发射口中心: (9.47, 8.70, -3.15)
        // scope_obj_bell 物镜前镜面: (8.00, 11.90, 6.60)
        // muzzle_crown 枪口中心: (8.00, 8.75, -16.00)
        float basisScale = Math.abs(pose.m00()) + Math.abs(pose.m01()) + Math.abs(pose.m02());
        Vec3 laserPos = sre$modelPointToWorld(pose, camPos, 9.47F / 16.0F, 8.70F / 16.0F, -3.15F / 16.0F);
        Vec3 scopePos = sre$modelPointToWorld(pose, camPos, 8.00F / 16.0F, 11.90F / 16.0F, 6.60F / 16.0F);
        Vec3 muzzlePos = sre$modelPointToWorld(pose, camPos, 8.00F / 16.0F, 8.75F / 16.0F, -16.00F / 16.0F);
        matrices.popPose();

        // 过滤 GUI 内人物预览等非 3D 世界渲染矩阵，确保仅记录真实世界坐标
        if (basisScale < 5.0F && laserPos.distanceToSqr(player.getEyePosition()) < 6.25D) {
            SniperLaserDotRenderer.recordXm20WorldAnchors(player, laserPos, scopePos, muzzlePos);
        }
    }

    private static Vec3 sre$modelPointToWorld(Matrix4f pose, Vec3 camPos, float x, float y, float z) {
        Vector4f v = new Vector4f(x, y, z, 1.0F);
        pose.transform(v);
        return new Vec3(camPos.x + v.x(), camPos.y + v.y(), camPos.z + v.z());
    }
}
