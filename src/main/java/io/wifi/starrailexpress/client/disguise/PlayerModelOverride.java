package io.wifi.starrailexpress.client.disguise;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 人形玩家模型替换接口：在保留原版 {@code PlayerRenderer} 完整渲染链路的前提下，
 * 仅替换玩家本体的 {@link PlayerModel}、实体贴图与第一人称手臂。
 * <p>
 * 因为渲染实体仍然是 {@link AbstractClientPlayer} 且继续走 {@code PlayerRenderer}，
 * 所有持枪/双手步枪/球棒/蓄力动画、帽子、背饰、手铐、C4、武器皮肤、枪口特效、
 * 表情、坐姿与潜行均无需任何额外 Mixin 即可原生生效。
 */
@Environment(EnvType.CLIENT)
public interface PlayerModelOverride {

    List<PlayerModelOverride> REGISTRY = new CopyOnWriteArrayList<>();

    /**
     * 判断该玩家当前是否启用此人形模型替换。
     */
    boolean matches(AbstractClientPlayer player);

    /**
     * 返回替换玩家本体所用的 {@link PlayerModel}（建议缓存复用）。
     */
    PlayerModel<AbstractClientPlayer> getModel(AbstractClientPlayer player);

    /**
     * 返回该外观对应的实体贴图（替代玩家皮肤贴图）。
     */
    ResourceLocation getTexture(AbstractClientPlayer player);

    /**
     * 渲染第一人称手臂；默认直接绘制对应模型的手臂骨骼，实现类可按需覆写以微调对齐偏移。
     */
    default void renderFirstPersonHand(AbstractClientPlayer player, boolean rightHand, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight) {
        PlayerModel<AbstractClientPlayer> model = getModel(player);
        ModelPart arm = rightHand ? model.rightArm : model.leftArm;
        model.attackTime = 0.0F;
        model.crouching = false;
        model.riding = false;
        model.swimAmount = 0.0F;
        model.rightArmPose = HumanoidModel.ArmPose.EMPTY;
        model.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        model.setupAnim(player, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        arm.xRot = 0.0F;
        arm.yRot = 0.0F;
        arm.zRot = 0.0F;
        arm.render(poseStack, bufferSource.getBuffer(RenderType.entityCutoutNoCull(getTexture(player))),
                packedLight, OverlayTexture.NO_OVERLAY);
    }

    /** 注册一个玩家人形模型替换实现（幂等，重复注册自动忽略）。 */
    static void register(PlayerModelOverride override) {
        if (override != null && !REGISTRY.contains(override)) {
            REGISTRY.add(override);
        }
    }

    /** 解析该玩家当前命中的第一个人形模型替换；未命中返回 {@code null}。 */
    @Nullable
    static PlayerModelOverride resolve(AbstractClientPlayer player) {
        if (player == null || REGISTRY.isEmpty()) {
            return null;
        }
        for (PlayerModelOverride override : REGISTRY) {
            if (override.matches(player)) {
                return override;
            }
        }
        return null;
    }
}
