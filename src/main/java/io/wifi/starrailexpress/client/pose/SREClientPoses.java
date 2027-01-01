package io.wifi.starrailexpress.client.pose;

import io.wifi.starrailexpress.client.LizhuangDaoManager;
import io.wifi.starrailexpress.client.XingguangPoseManager;
import io.wifi.starrailexpress.client.emote.EmoteClientState;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customitem.CustomItemRuntime;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.crate.CrateShowcaseClient;

import java.util.HashMap;
import java.util.Map;

/**
 * StarRailExpress 内置玩家第三人称骨骼姿态（全部通过 {@link PlayerPoseRegistry} 普通注册，零独立 Mixin）：
 * <ul>
 *   <li>星光刀 / 猩红之爪 / 利装刀第三人称蓄力举刀（按实体 ID 维护独立插值，避免共享模型串扰）；</li>
 *   <li>表情动画（挥手/鼓掌/挠头/思考/指认/疑惑）与仓库开箱捧箱动作；</li>
 *   <li>自定义手铐四肢姿态（后铐/发抖/腿瘸/欧拉/举起）。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class SREClientPoses {

    private static final Map<Integer, ChargeBlend> CHARGE_BLENDS = new HashMap<>();

    private static final class ChargeBlend {
        float blend;
        long lastTick;
    }

    private SREClientPoses() {
    }

    public static void register() {
        PlayerPoseRegistry.register("sre:xingguang_charge", PlayerPoseRegistry.PRIORITY_ITEM,
                SREClientPoses::applyXingguangCharge);
        PlayerPoseRegistry.register("sre:emote_and_crate", PlayerPoseRegistry.PRIORITY_EMOTE,
                SREClientPoses::applyEmoteAndCrate);
        PlayerPoseRegistry.register("sre:custom_cuff", PlayerPoseRegistry.PRIORITY_RESTRAINT,
                SREClientPoses::applyCustomCuff);
    }

    // ==================== 1. 星光/猩红之爪/利装刀 第三人称蓄力 ====================

    private static boolean applyXingguangCharge(Player entity, PlayerModel<?> model,
                                                float limbSwing, float limbSwingAmount,
                                                float ageInTicks, float netHeadYaw, float headPitch) {
        if (!(entity instanceof AbstractClientPlayer player) || player.isSpectator()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
            return false;
        }

        ItemStack main = player.getMainHandItem();
        boolean xgCharge = player.isUsingItem() && XingguangPoseManager.isXingguangKnife(player, main);
        boolean clawCharge = player.isUsingItem() && XingguangPoseManager.isXinghongClaw(main);
        boolean lizhuangCharge = player.isUsingItem() && LizhuangDaoManager.isLizhuangDao(player, main);
        boolean charging = xgCharge || clawCharge || lizhuangCharge;

        int id = player.getId();
        ChargeBlend state = CHARGE_BLENDS.get(id);
        if (!charging && (state == null || state.blend < 0.01F)) {
            if (state != null) {
                CHARGE_BLENDS.remove(id);
            }
            return false;
        }
        if (state == null) {
            if (CHARGE_BLENDS.size() > 64) {
                CHARGE_BLENDS.clear();
            }
            state = new ChargeBlend();
            CHARGE_BLENDS.put(id, state);
        }

        long tick = player.level() != null ? player.level().getGameTime() : 0L;
        float dt = state.blend <= 0.01F ? 0.05F
                : Mth.clamp((float) (tick - state.lastTick), 1.0F, 5.0F) * 0.05F;
        state.lastTick = tick;
        float f = 1.0F - (float) Math.pow(0.5D, dt / 0.05F);
        state.blend += ((charging ? 1.0F : 0.0F) - state.blend) * f;
        if (charging && state.blend < 0.6F) {
            state.blend += 0.02F;
        }
        if (state.blend <= 0.01F) {
            CHARGE_BLENDS.remove(id);
            return false;
        }

        float targetX = lizhuangCharge ? -1.90F : clawCharge ? -2.60F : -1.45F;
        float targetZ = lizhuangCharge ? 0.20F : clawCharge ? 0.25F : 0.15F;
        model.rightArm.xRot = Mth.lerp(state.blend, model.rightArm.xRot, targetX);
        model.rightArm.yRot = Mth.lerp(state.blend, model.rightArm.yRot, 0.0F);
        model.rightArm.zRot = Mth.lerp(state.blend, model.rightArm.zRot, targetZ);
        if (charging && model.rightArm.xRot > targetX + 0.1F) {
            model.rightArm.xRot -= 0.04F;
        }
        return true;
    }

    // ==================== 2. 表情动画与开箱捧箱展示 ====================

    private static boolean applyEmoteAndCrate(Player player, PlayerModel<?> model,
                                              float limbSwing, float limbSwingAmount,
                                              float ageInTicks, float netHeadYaw, float headPitch) {
        if (!(player.level() instanceof ClientLevel clientLevel)) {
            return false;
        }
        EmoteClientState.Entry entry = EmoteClientState.get(player.getId());
        if (entry == null) {
            return CrateShowcaseClient.applyPlayerPose(player, model, ageInTicks);
        }
        float t = (clientLevel.getGameTime() - entry.startGameTick()) + (ageInTicks - player.tickCount);
        if (t < 0.0F || t > entry.emote().durationTicks() + 5.0F) {
            return false;
        }

        switch (entry.emote()) {
            case WAVE -> {
                model.rightArm.xRot = -(float) Math.PI * 0.92F;
                model.rightArm.yRot = 0.0F;
                model.rightArm.zRot = -0.15F + Mth.sin(t * 0.35F) * 0.3F;
                model.leftArm.xRot = 0.05F;
                model.leftArm.yRot = 0.0F;
                model.leftArm.zRot = 0.05F;
                model.head.zRot = Mth.sin(t * 0.175F) * 0.06F;
            }
            case CLAP -> {
                float clap = Math.abs(Mth.sin(t * 0.45F));
                model.rightArm.xRot = -1.35F;
                model.rightArm.yRot = -0.5F + clap * 0.45F;
                model.rightArm.zRot = 0.0F;
                model.leftArm.xRot = -1.35F;
                model.leftArm.yRot = 0.5F - clap * 0.45F;
                model.leftArm.zRot = 0.0F;
                model.head.xRot = 0.12F;
            }
            case SCRATCH_HEAD -> {
                model.rightArm.xRot = -2.6F;
                model.rightArm.yRot = 0.3F + Mth.sin(t * 0.4F) * 0.25F;
                model.rightArm.zRot = -0.8F;
                model.leftArm.xRot = 0.05F;
                model.leftArm.yRot = 0.0F;
                model.leftArm.zRot = 0.05F;
                model.head.xRot = 0.06F;
                model.head.yRot = 0.12F;
                model.head.zRot = 0.05F;
            }
            case THINK -> {
                model.leftArm.xRot = -1.45F;
                model.leftArm.yRot = 0.5F;
                model.leftArm.zRot = 0.15F;
                model.rightArm.xRot = -2.5F;
                model.rightArm.yRot = -0.35F;
                model.rightArm.zRot = -0.3F;
                model.head.xRot = 0.25F + Mth.sin(t * 0.06F) * 0.03F;
                model.head.yRot = 0.12F;
                model.head.zRot = 0.06F;
            }
            case POINT -> {
                model.rightArm.xRot = -(float) Math.PI / 2.0F + model.head.xRot;
                model.rightArm.yRot = model.head.yRot - 0.05F;
                model.rightArm.zRot = 0.0F;
                model.leftArm.xRot = 0.05F;
                model.leftArm.yRot = 0.0F;
                model.leftArm.zRot = 0.05F;
            }
            case CONFUSED -> {
                float sway = Mth.sin(t * 0.12F);
                model.rightArm.xRot = -0.25F;
                model.rightArm.yRot = 0.0F;
                model.rightArm.zRot = -0.55F + sway * 0.05F;
                model.leftArm.xRot = -0.25F;
                model.leftArm.yRot = 0.0F;
                model.leftArm.zRot = 0.55F - sway * 0.05F;
                model.head.xRot = 0.12F;
                model.head.zRot = sway * 0.18F;
            }
        }
        return true;
    }

    // ==================== 3. 自定义手铐四肢姿态 ====================

    private static boolean applyCustomCuff(Player player, PlayerModel<?> model,
                                           float limbSwing, float limbSwingAmount,
                                           float ageInTicks, float netHeadYaw, float headPitch) {
        CustomItemData data = CustomItemRuntime.getCuffData(player);
        if (data == null || data.kind() != CustomItemData.Kind.CUFF) {
            return false;
        }
        switch (data.cuffPose()) {
            case NONE, SIT, SWIM -> {
                return false;
            }
            case CUFFS -> {
                setCuffedArm(model.rightArm, true);
                setCuffedArm(model.leftArm, false);
            }
            case TREMBLE -> {
                float lean = Mth.sin(ageInTicks * 1.35F) * 0.035F;
                float nod = Mth.cos(ageInTicks * 1.7F) * 0.018F;
                model.head.zRot = lean;
                model.body.zRot = lean;
                model.rightArm.zRot += lean;
                model.leftArm.zRot += lean;
                model.rightLeg.zRot += lean;
                model.leftLeg.zRot += lean;
                model.head.xRot += nod;
            }
            case LIMP -> {
                if (limbSwingAmount < 0.01F) {
                    return false;
                }
                float weak = Math.min(1.0F, limbSwingAmount);
                float twist = 0.10F * 0.6F + 0.18F * weak;
                model.rightLeg.xRot *= 1.0F - 0.78F * weak;
                model.rightLeg.zRot = twist;
                model.leftLeg.xRot *= 1.0F + 0.26F * weak;
            }
            case ORA -> {
                float wave = ageInTicks * 1.85F;
                model.rightArm.xRot = -2.05F + Mth.sin(wave) * 1.35F;
                model.leftArm.xRot = -2.05F + Mth.sin(wave + (float) Math.PI) * 1.35F;
                model.rightArm.zRot = 0.18F;
                model.leftArm.zRot = -0.18F;
                model.rightArm.yRot = -0.12F;
                model.leftArm.yRot = 0.12F;
            }
            case HOLD -> {
                model.rightArm.xRot = -1.45F;
                model.leftArm.xRot = -1.20F;
                model.rightArm.yRot = -0.30F;
                model.leftArm.yRot = 0.30F;
                model.rightArm.zRot = 0.10F;
                model.leftArm.zRot = -0.10F;
            }
        }
        return true;
    }

    private static void setCuffedArm(ModelPart arm, boolean right) {
        float sign = right ? 1.0F : -1.0F;
        arm.xRot = (float) (Math.PI * 0.35);
        arm.yRot = sign * 0.7F;
        arm.zRot = sign * 0.2F;
    }
}
