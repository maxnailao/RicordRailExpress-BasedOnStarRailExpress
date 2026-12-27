package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.handcuffs.HandcuffsClientState;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第三人称手铐姿态 Mixin：
 * <ul>
 *   <li>在 {@code setupAnim} 末尾执行（晚于原版潜行手臂偏移与呼吸摆动），保证潜行时双臂角度稳定不乱飞。</li>
 *   <li>明确区分<b>前铐</b>（双臂自然收拢于胸腹前方）与<b>后铐</b>（双臂反剪于腰后）。</li>
 *   <li>挣扎时仅跟随每秒一次的金属音效脉冲（{@code pulse}）短促向外“震一下”并立即回稳，绝不持续乱甩。</li>
 * </ul>
 */
@Mixin(HumanoidModel.class)
public abstract class HandCuffsPoseMixin<T extends LivingEntity> {

    @Shadow
    @Final
    public ModelPart leftArm;

    @Shadow
    @Final
    public ModelPart rightArm;

    @Shadow
    public boolean crouching;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void noellesroles$applyCuffedPose(T entity, float limbSwing, float limbSwingAmount,
                                              float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!isHandCuffed(entity)) return;
        Player player = (Player) entity;
        applyCuffedPose(player, this.rightArm, true, this.crouching);
        applyCuffedPose(player, this.leftArm, false, this.crouching);
        if ((Object) this instanceof PlayerModel<?> playerModel) {
            playerModel.leftSleeve.copyFrom(this.leftArm);
            playerModel.rightSleeve.copyFrom(this.rightArm);
        }
    }

    @Unique
    private boolean isHandCuffed(T entity) {
        Minecraft mc = Minecraft.getInstance();
        if (entity == mc.player && mc.options.getCameraType().isFirstPerson()) {
            return false;
        }
        return entity instanceof Player player && HandCuffsItem.hasHandCuff(player);
    }

    @Unique
    private static void applyCuffedPose(Player player, ModelPart arm, boolean isRight, boolean crouching) {
        boolean front = HandCuffsItem.isCuffedFromFront(player);
        float sign = isRight ? 1.0F : -1.0F;

        Minecraft mc = Minecraft.getInstance();
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(true);
        HandcuffsClientState.PlayerCuffVisual visual = HandcuffsClientState.get(player);

        // 仅由离散脉冲驱动“震一下”（0 -> 1 -> 0，每次声音间隔短促抖一下后马上稳住）
        float pulse = visual != null ? visual.pulse(partialTick) : 0.0F;
        float lockProg = visual != null ? visual.lockProgress(partialTick) : 1.0F;

        // 单次干净利落的外拉-回弹曲线（先略外拉，再回弹收稳，无连续甩臂）
        float jolt = (float) Math.sin(pulse * Math.PI);
        float lockRecoil = lockProg < 1.0F ? (float) Math.sin(lockProg * Math.PI) * 0.10F : 0.0F;

        float pullOutY = jolt * 0.11F;
        float pullOutZ = jolt * 0.055F;
        float pullLiftX = jolt * 0.045F;

        if (front) {
            // === 前铐姿态 ===
            // 双臂向前并拢于小腹/胸前，潜行时微调跟随躯干前倾保持自然
            float crouchComp = crouching ? 0.18F : 0.0F;
            arm.xRot = -0.86F + crouchComp - lockRecoil - pullLiftX;
            arm.yRot = sign * (-0.46F + pullOutY);
            arm.zRot = sign * (-0.14F + pullOutZ);
        } else {
            // === 后铐姿态 ===
            // 双臂自然反剪于腰后两侧，保留适度双腕间距让中间 3 节铁链清晰可见；
            // 潜行时躯干前倾（body.xRot=0.5），适当增大 xRot 让手臂继续紧贴腰后而不穿胸
            float crouchComp = crouching ? 0.24F : 0.0F;
            arm.xRot = 0.72F + crouchComp + lockRecoil + pullLiftX;
            arm.yRot = sign * (0.46F - pullOutY);
            arm.zRot = sign * (0.14F - pullOutZ);
        }
    }
}
